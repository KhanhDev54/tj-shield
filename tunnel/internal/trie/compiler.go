package trie

import (
	"bufio"
	"encoding/binary"
	"encoding/json"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"sort"
	"strings"

	"github.com/nqmgaming/blockads-tunnel/internal/atomicfile"
	"github.com/nqmgaming/blockads-tunnel/internal/bloom"
)

// CompileFilterList parses a local raw filter list at inputPath and writes
// .trie, .bloom, and optional sidecar .css, .scriptlets, and .modules.json files.
// Returns the number of compiled rules, or an error.
func CompileFilterList(inputPath, triePath, bloomPath string) (int, error) {
	f, err := os.Open(inputPath)
	if err != nil {
		return 0, fmt.Errorf("open input: %w", err)
	}
	defer f.Close()

	domains := make(map[string]struct{})
	exceptions := newExceptionSet()
	seenCSS := make(map[string]struct{})
	seenScriptlets := make(map[string]struct{})
	var cssRules []string
	var scriptlets []string

	domainModules := make(map[string]*domainModuleRules)
	seenGlobalCSS := make(map[string]struct{})
	var globalCSS []string
	seenGlobalPaths := make(map[string]struct{})
	var globalBlockPaths []string

	scanner := bufio.NewScanner(f)
	scanner.Buffer(make([]byte, 256*1024), 1024*1024)
	for scanner.Scan() {
		rawLine := strings.TrimSpace(scanner.Text())
		if rawLine == "" || strings.HasPrefix(rawLine, "!") || (strings.HasPrefix(rawLine, "#") && !strings.HasPrefix(rawLine, "##")) {
			continue
		}

		// 1. Extract Scriptlet Rules
		if strings.Contains(rawLine, "##+js(") || strings.Contains(rawLine, "#%#//scriptlet(") {
			if _, exists := seenScriptlets[rawLine]; !exists {
				seenScriptlets[rawLine] = struct{}{}
				scriptlets = append(scriptlets, rawLine)
			}
			continue
		}

		// 2. Extract Cosmetic CSS Rules (generic ## and domain-specific domain##)
		if doms, selector, ok := parseCosmeticRule(rawLine); ok {
			if len(doms) == 0 {
				rule := "##" + selector
				if _, exists := seenCSS[rule]; !exists {
					seenCSS[rule] = struct{}{}
					cssRules = append(cssRules, rule)
				}
				if _, exists := seenGlobalCSS[selector]; !exists {
					seenGlobalCSS[selector] = struct{}{}
					globalCSS = append(globalCSS, selector)
				}
			} else {
				fullRule := strings.Join(doms, ",") + "##" + selector
				if _, exists := seenCSS[fullRule]; !exists {
					seenCSS[fullRule] = struct{}{}
					cssRules = append(cssRules, fullRule)
				}
				for _, d := range doms {
					if strings.HasPrefix(d, "~") {
						continue
					}
					mod, exists := domainModules[d]
					if !exists {
						mod = &domainModuleRules{}
						domainModules[d] = mod
					}
					mod.CSS = append(mod.CSS, selector)
				}
			}
			continue
		}

		// 3. Extract URL Network Path Rules
		if targetDomain, pathPattern, ok := parseNetworkPathRule(rawLine); ok {
			if targetDomain == "*" {
				if _, exists := seenGlobalPaths[pathPattern]; !exists {
					seenGlobalPaths[pathPattern] = struct{}{}
					globalBlockPaths = append(globalBlockPaths, pathPattern)
				}
			} else {
				mod, exists := domainModules[targetDomain]
				if !exists {
					mod = &domainModuleRules{}
					domainModules[targetDomain] = mod
				}
				mod.BlockPaths = append(mod.BlockPaths, pathPattern)
			}
		}

		// 4. Extract Domains (for DNS Trie & Bloom)
		if strings.HasPrefix(rawLine, "@@") {
			exceptions.addException(rawLine)
			continue
		}
		d := parseDomainLine(rawLine)
		if d != "" {
			domains[d] = struct{}{}
			exceptions.noteBlock(d, rawLine)
		}
	}
	if err := scanner.Err(); err != nil {
		return 0, fmt.Errorf("scan input: %w", err)
	}

	exceptions.resolve(domains)

	hasModules := len(domainModules) > 0 || len(globalCSS) > 0 || len(globalBlockPaths) > 0
	if len(domains) == 0 && len(cssRules) == 0 && len(scriptlets) == 0 && !hasModules {
		return 0, fmt.Errorf("no valid rules found in filter list")
	}

	// Build trie (even if 0 domains, write valid empty trie so loader succeeds)
	root := newTrieBuilderNode()
	for d := range domains {
		root.insert(d, nodeBlocked)
	}
	for d := range exceptions.effective {
		root.insert(d, nodeAllowed)
	}
	if err := root.saveToFile(triePath); err != nil {
		return 0, fmt.Errorf("write trie: %w", err)
	}

	// Build bloom filter
	bloomFilter := bloom.NewBloomBuilder(len(domains), 0.001)
	for d := range domains {
		bloomFilter.Add(d)
	}
	if err := bloomFilter.SaveToFile(bloomPath); err != nil {
		return 0, fmt.Errorf("write bloom: %w", err)
	}

	// Write optional sidecar files (.css, .scriptlets, .modules.json) next to triePath
	basePath := strings.TrimSuffix(triePath, ".trie")
	if len(cssRules) > 0 {
		_ = os.WriteFile(basePath+".css", []byte(strings.Join(cssRules, "\n")+"\n"), 0644)
	}
	if len(scriptlets) > 0 {
		sort.Strings(scriptlets)
		_ = os.WriteFile(basePath+".scriptlets", []byte(strings.Join(scriptlets, "\n")+"\n"), 0644)
	}
	if hasModules {
		pkg := &moduleRulesPackage{
			Name:             filepath.Base(basePath),
			RuleCount:        len(domains) + len(cssRules) + len(scriptlets),
			Domains:          domainModules,
			GlobalCSS:        globalCSS,
			GlobalBlockPaths: globalBlockPaths,
		}
		if modBytes, err := json.Marshal(pkg); err == nil {
			_ = os.WriteFile(basePath+".modules.json", modBytes, 0644)
		}
	}

	effectiveCount := len(domains)
	if effectiveCount == 0 {
		effectiveCount = len(cssRules) + len(scriptlets)
		if effectiveCount == 0 {
			effectiveCount = len(domainModules) + len(globalBlockPaths)
		}
	}

	fmt.Fprintf(os.Stderr, "[BlockAds/Go] Compiled %d domains, %d CSS, %d scriptlets → %s\n",
		len(domains), len(cssRules), len(scriptlets), triePath)
	return effectiveCount, nil
}

type trieBuilderNode struct {
	children map[string]*trieBuilderNode
	kind     byte
}

func newTrieBuilderNode() *trieBuilderNode {
	return &trieBuilderNode{children: make(map[string]*trieBuilderNode)}
}

func (n *trieBuilderNode) insert(domain string, kind byte) {
	labels := strings.Split(domain, ".")
	node := n
	for i := len(labels) - 1; i >= 0; i-- {
		label := labels[i]
		child, ok := node.children[label]
		if !ok {
			child = newTrieBuilderNode()
			node.children[label] = child
		}
		node = child
	}
	node.kind = kind
}

func (n *trieBuilderNode) saveToFile(path string) error {
	type bfsEntry struct {
		node   *trieBuilderNode
		offset int
	}

	nodeCount := 0
	domainCount := 0
	var countNodes func(node *trieBuilderNode)
	countNodes = func(node *trieBuilderNode) {
		nodeCount++
		if node.kind == nodeBlocked {
			domainCount++
		}
		for _, child := range node.children {
			countNodes(child)
		}
	}
	countNodes(n)

	queue := []bfsEntry{{node: n, offset: headerSize}}
	currentOffset := headerSize
	offsets := make(map[*trieBuilderNode]int)

	for len(queue) > 0 {
		entry := queue[0]
		queue = queue[1:]

		offsets[entry.node] = currentOffset

		nodeSize := 1 + 4
		sortedLabels := sortedKeys(entry.node.children)
		for _, label := range sortedLabels {
			nodeSize += 2 + len(label) + 4
		}
		currentOffset += nodeSize

		for _, label := range sortedLabels {
			child := entry.node.children[label]
			queue = append(queue, bfsEntry{node: child})
		}
	}

	return atomicfile.Write(path, func(w io.Writer) error {
		buf := binary.BigEndian.AppendUint32(nil, trieMagic)
		buf = binary.BigEndian.AppendUint32(buf, trieVersion)
		buf = binary.BigEndian.AppendUint32(buf, uint32(nodeCount))
		buf = binary.BigEndian.AppendUint32(buf, uint32(domainCount))
		if _, err := w.Write(buf); err != nil {
			return err
		}

		queue := []*trieBuilderNode{n}
		for len(queue) > 0 {
			node := queue[0]
			queue = queue[1:]

			buf = append(buf[:0], node.kind)
			sortedLabels := sortedKeys(node.children)
			buf = binary.BigEndian.AppendUint32(buf, uint32(len(sortedLabels)))
			for _, label := range sortedLabels {
				child := node.children[label]
				buf = binary.BigEndian.AppendUint16(buf, uint16(len(label)))
				buf = append(buf, label...)
				buf = binary.BigEndian.AppendUint32(buf, uint32(offsets[child]))
				queue = append(queue, child)
			}
			if _, err := w.Write(buf); err != nil {
				return err
			}
		}
		return nil
	})
}

func sortedKeys(m map[string]*trieBuilderNode) []string {
	keys := make([]string, 0, len(m))
	for k := range m {
		keys = append(keys, k)
	}
	sort.Strings(keys)
	return keys
}
