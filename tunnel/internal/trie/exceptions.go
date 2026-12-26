package trie

import "strings"

// exceptionSet collects a list's exception rules (@@||example.com^) and decides
// which ones hold against the same list's $important blocks.
type exceptionSet struct {
	plain           map[string]struct{}
	important       map[string]struct{}
	importantBlocks map[string]struct{}
	// effective is filled by resolve: the exceptions to write to the trie.
	effective map[string]struct{}
}

func newExceptionSet() *exceptionSet {
	return &exceptionSet{
		plain:           make(map[string]struct{}),
		important:       make(map[string]struct{}),
		importantBlocks: make(map[string]struct{}),
		effective:       make(map[string]struct{}),
	}
}

func (s *exceptionSet) addException(line string) {
	domain, important := parseExceptionLine(line)
	switch {
	case domain == "":
	case important:
		s.important[domain] = struct{}{}
	default:
		s.plain[domain] = struct{}{}
	}
}

func (s *exceptionSet) noteBlock(domain, line string) {
	_, options, _ := strings.Cut(line, "$")
	for _, opt := range strings.Split(options, ",") {
		if strings.EqualFold(strings.TrimSpace(opt), "important") {
			s.importantBlocks[domain] = struct{}{}
		}
	}
}

// resolve picks the exceptions that hold and removes the domains they cover from
// blocked. A plain exception that overlaps an $important block, above or below
// it, is dropped whole: the list author wants that block kept.
func (s *exceptionSet) resolve(blocked map[string]struct{}) {
	underImportantBlock := make(map[string]struct{})
	for d := range s.importantBlocks {
		forEachParent(d, func(parent string) { underImportantBlock[parent] = struct{}{} })
	}
	for d := range s.plain {
		if _, overlaps := underImportantBlock[d]; !overlaps && !covers(s.importantBlocks, d) {
			s.effective[d] = struct{}{}
		}
	}
	for d := range s.important {
		s.effective[d] = struct{}{}
	}
	if len(s.effective) == 0 {
		return
	}
	for d := range blocked {
		if covers(s.effective, d) {
			delete(blocked, d)
		}
	}
}

// covers reports whether set holds domain or one of its parents.
func covers(set map[string]struct{}, domain string) bool {
	found := false
	forEachParent(domain, func(d string) {
		if _, ok := set[d]; ok {
			found = true
		}
	})
	return found
}

// forEachParent calls visit with domain and then each of its parents.
func forEachParent(domain string, visit func(string)) {
	for {
		visit(domain)
		dot := strings.IndexByte(domain, '.')
		if dot < 0 {
			return
		}
		domain = domain[dot+1:]
	}
}

// parseExceptionLine returns the domain a rule allows outright. Rules that allow
// only part of a site's traffic (a path, a request type, one page) return "",
// because a DNS answer can't be that specific.
func parseExceptionLine(line string) (domain string, important bool) {
	rule, ok := strings.CutPrefix(strings.TrimSpace(line), "@@||")
	if !ok {
		return "", false
	}
	rule, options, _ := strings.Cut(rule, "$")
	for _, opt := range strings.Split(options, ",") {
		switch strings.ToLower(strings.TrimSpace(opt)) {
		case "":
		case "important":
			important = true
		default:
			return "", false
		}
	}
	if strings.Contains(rule, "*") {
		return "", false
	}
	domain = parseDomainLine("||" + rule)
	if !strings.Contains(domain, ".") {
		return "", false
	}
	return domain, important
}
