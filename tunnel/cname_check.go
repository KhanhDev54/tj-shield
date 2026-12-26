package tunnel

import (
	"strings"

	"github.com/miekg/dns"
)

// cnameCheck selects what a DNS answer's CNAME targets are checked against.
// Trackers hide behind a subdomain of the site they track, and only the CNAME
// in the answer names them.
type cnameCheck int

const (
	// cnameSkip: the user or a rule allowed the queried domain itself.
	cnameSkip cnameCheck = iota
	// cnameSecurity: ads are allowed for the moment, malware is not.
	cnameSecurity
	cnameAll
)

// blockedCNAME returns what blocks a CNAME target in the answer for domain, or
// "" when nothing does.
func (e *Engine) blockedCNAME(domain string, resp []byte, check cnameCheck) string {
	if check == cnameSkip {
		return ""
	}
	var msg dns.Msg
	if err := msg.Unpack(resp); err != nil {
		return ""
	}
	for _, rr := range msg.Answer {
		cname, ok := rr.(*dns.CNAME)
		if !ok {
			continue
		}
		target := strings.ToLower(strings.TrimSuffix(cname.Target, "."))
		if check == cnameSecurity {
			if ids := e.filters.matchSecurity(target); len(ids) > 0 {
				return strings.Join(ids, ",")
			}
			continue
		}
		if e.domainChecker != nil {
			switch e.domainChecker.HasCustomRule(target) {
			case 0:
				return ""
			case 1:
				if reason := e.domainChecker.GetBlockReason(target); reason != "" {
					return reason
				}
				return "custom"
			}
		}
		if ids := e.filters.matchCNAME(domain, target); len(ids) > 0 {
			return strings.Join(ids, ",")
		}
	}
	return ""
}
