package trie

import (
	"strings"
	"testing"
)

func TestParseExceptionLine(t *testing.T) {
	cases := []struct {
		line      string
		domain    string
		important bool
	}{
		{"@@||good.example.com^", "good.example.com", false},
		{"@@||good.example.com^|", "good.example.com", false},
		{"@@||GOOD.example.com", "good.example.com", false},
		{"@@||good.example.com^$important", "good.example.com", true},
		{"@@||example.com^$script", "", false},
		{"@@||example.com^$generichide", "", false},
		{"@@||example.com^$dnstype=A", "", false},
		{"@@||example.com/ads.js", "", false},
		{"@@||*.example.com^", "", false},
		{"@@||com^", "", false},
		{"@@example.com", "", false},
		{"@@/banner/", "", false},
	}
	for _, tc := range cases {
		domain, important := parseExceptionLine(tc.line)
		if domain != tc.domain || important != tc.important {
			t.Errorf("parseExceptionLine(%q) = %q, %v, want %q, %v", tc.line, domain, important, tc.domain, tc.important)
		}
	}
}

func TestExceptionsOverrideBlocksOfTheSameList(t *testing.T) {
	tr, n := compile(t, strings.Join([]string{
		"||example.com^",
		"@@||good.example.com^",
		"||deep.good.example.com^",
		"||same.example.net^",
		"@@||same.example.net^",
		"||kept.example.org^$important",
		"@@||kept.example.org^",
		"@@||example.org^",
		"@@||sub.kept.example.org^",
		"||forced.example.io^$important",
		"@@||forced.example.io^$important",
	}, "\n"))

	if n != 2 { // example.com and kept.example.org
		t.Errorf("compiled %d domains, want 2", n)
	}
	for domain, want := range map[string]bool{
		"example.com":           true,
		"other.example.com":     true,
		"good.example.com":      false,
		"x.good.example.com":    false,
		"deep.good.example.com": false,
		"notgood.example.com":   true,
		"same.example.net":      false,
		"kept.example.org":      true,
		"sub.kept.example.org":  true,
		"forced.example.io":     false,
	} {
		if got := tr.ContainsOrParent(domain); got != want {
			t.Errorf("ContainsOrParent(%q) = %v, want %v", domain, got, want)
		}
	}
	if !tr.Allows("x.good.example.com") || tr.Allows("example.com") || tr.Allows("unlisted.test") {
		t.Error("Allows must report only domains an exception covers")
	}
}
