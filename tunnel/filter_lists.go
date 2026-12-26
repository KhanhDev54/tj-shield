package tunnel

import (
	"path/filepath"
	"strings"
	"sync"
)

// filterList is one compiled list: its trie and the bloom filter that
// pre-screens it. bloom is nil when the file is missing or unreadable.
type filterList struct {
	id    string
	trie  *MmapTrie
	bloom *BloomFilter
}

func (l *filterList) blocks(domain string) bool {
	if l.bloom != nil && !l.bloom.MightContainDomainOrParent(domain) {
		return false
	}
	return l.trie.ContainsOrParent(domain)
}

func (l *filterList) close() {
	l.trie.Close()
	if l.bloom != nil {
		l.bloom.Close()
	}
}

// filterLists holds the lists in use. Lookups read memory-mapped files, so they
// keep the read lock until done: unmapping a list under a lookup crashes the app.
type filterLists struct {
	mu       sync.RWMutex
	security []filterList
	ads      []filterList
}

// replace swaps in new lists and unmaps the old ones once no lookup uses them.
func (f *filterLists) replace(security, ads []filterList) {
	f.mu.Lock()
	old := append(f.security, f.ads...)
	f.security, f.ads = security, ads
	f.mu.Unlock()
	for i := range old {
		old[i].close()
	}
}

// match returns the IDs of every list that blocks domain, security lists first,
// so each list is credited in the statistics.
func (f *filterLists) match(domain string) []string {
	f.mu.RLock()
	defer f.mu.RUnlock()
	return appendMatches(appendMatches(nil, f.security, domain), f.ads, domain)
}

func (f *filterLists) matchSecurity(domain string) []string {
	f.mu.RLock()
	defer f.mu.RUnlock()
	return appendMatches(nil, f.security, domain)
}

func appendMatches(ids []string, lists []filterList, domain string) []string {
	for i := range lists {
		if lists[i].blocks(domain) {
			ids = append(ids, lists[i].id)
		}
	}
	return ids
}

// loadFilterLists maps the tries at the comma-separated paths. A trie is paired
// with the bloom filter of the same base name, never by position: screening a
// list with another list's bloom filter would hide its matches.
func loadFilterLists(triePathsCsv, bloomPathsCsv string) []filterList {
	bloomPaths := make(map[string]string)
	for _, path := range splitPaths(bloomPathsCsv) {
		bloomPaths[strings.TrimSuffix(filepath.Base(path), ".bloom")] = path
	}

	var lists []filterList
	for _, path := range splitPaths(triePathsCsv) {
		trie, err := LoadMmapTrie(path)
		if err != nil {
			logf("Failed to load filter trie %s: %v", path, err)
			continue
		}
		list := filterList{id: strings.TrimSuffix(filepath.Base(path), ".trie"), trie: trie}
		if bloomPath, ok := bloomPaths[list.id]; ok {
			if list.bloom, err = LoadBloomFilter(bloomPath); err != nil {
				logf("Failed to load bloom filter %s: %v", bloomPath, err)
				list.bloom = nil
			}
		}
		lists = append(lists, list)
	}
	return lists
}

func splitPaths(csv string) []string {
	var paths []string
	for _, path := range strings.Split(csv, ",") {
		if path = strings.TrimSpace(path); path != "" {
			paths = append(paths, path)
		}
	}
	return paths
}

// matchCNAME returns the IDs of the lists that block target, a CNAME in the
// answer for domain. Ad lists are ignored when one of them has an exception for
// domain: such exceptions are mostly written for exactly this case.
func (f *filterLists) matchCNAME(domain, target string) []string {
	f.mu.RLock()
	defer f.mu.RUnlock()
	ids := appendMatches(nil, f.security, target)
	adIDs := appendMatches(nil, f.ads, target)
	if len(adIDs) == 0 {
		return ids
	}
	for i := range f.ads {
		if f.ads[i].trie.Allows(domain) {
			return ids
		}
	}
	return append(ids, adIDs...)
}
