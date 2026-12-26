package tunnel

import (
	"testing"

	"github.com/miekg/dns"
)

// Both DNS paths (TUN and root-mode server) must treat a CNAME target alike.
func TestCNAMETargetsAreChecked(t *testing.T) {
	adTrie, adBloom := compileTrie(t, "ads", "||tracker.example^", "@@||fine.shop.example^")
	secTrie, secBloom := compileTrie(t, "malware", "evil.example")

	cases := []struct {
		name, domain, target string
		custom               map[string]int
		appRules             fakeAppRules
		wantBy               string // "" = answered
	}{
		{name: "tracker behind a subdomain", domain: "metrics.shop.example", target: "shop.Tracker.example.", wantBy: "ads"},
		{name: "malware behind a subdomain", domain: "cdn.shop.example", target: "evil.example.", wantBy: "malware"},
		{name: "harmless target", domain: "www.shop.example", target: "cdn.example.", wantBy: ""},
		{name: "list exception for the queried domain", domain: "fine.shop.example", target: "shop.tracker.example.", wantBy: ""},
		{name: "exception in an ad list does not allow malware", domain: "fine.shop.example", target: "evil.example.", wantBy: "malware"},
		{name: "user allows the queried domain", domain: "metrics.shop.example", target: "shop.tracker.example.",
			custom: map[string]int{"metrics.shop.example": 0}, wantBy: ""},
		{name: "user allows the target", domain: "metrics.shop.example", target: "shop.tracker.example.",
			custom: map[string]int{"shop.tracker.example": 0}, wantBy: ""},
		{name: "user blocks the target", domain: "www.shop.example", target: "cdn.example.",
			custom: map[string]int{"cdn.example": 1}, wantBy: "custom"},
		{name: "unblocked game may reach ads", domain: "metrics.shop.example", target: "shop.tracker.example.",
			appRules: fakeAppRules{"metrics.shop.example": AppRuleAllowKeepSecurity}, wantBy: ""},
		{name: "unblocked game still can't reach malware", domain: "cdn.shop.example", target: "evil.example.",
			appRules: fakeAppRules{"cdn.shop.example": AppRuleAllowKeepSecurity}, wantBy: "malware"},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			up := startUpstream(t, func(r *dns.Msg) *dns.Msg {
				m := new(dns.Msg)
				m.SetReply(r)
				cname, _ := dns.NewRR(r.Question[0].Name + " 60 IN CNAME " + tc.target)
				a, _ := dns.NewRR(tc.target + " 60 IN A 192.0.2.1")
				m.Answer = []dns.RR{cname, a}
				return m
			})
			setup := func(e *Engine) {
				e.SetTries(adTrie, secTrie, adBloom, secBloom)
				e.SetDomainChecker(&fakeChecker{custom: tc.custom})
				e.SetAppResolver(&fakeAppResolver{name: "com.game"})
				e.SetAppDomainChecker(tc.appRules)
			}
			wantIP := "192.0.2.1"
			if tc.wantBy != "" {
				wantIP = "0.0.0.0"
			}
			check := func(path string, m *dns.Msg, log []logEntry) {
				if ips := answerIPs(m); len(ips) != 1 || ips[0] != wantIP {
					t.Errorf("%s: answer = %v, want %s", path, ips, wantIP)
				}
				if len(log) != 1 || log[0].blockedBy != tc.wantBy || log[0].blocked != (tc.wantBy != "") {
					t.Errorf("%s: log = %+v, want blockedBy %q", path, log, tc.wantBy)
				}
			}

			h := newTunHarness(t, up.addr)
			setup(h.e)
			h.e.handleDNSQuery(queryInfo(t, tc.domain, dns.TypeA))
			check("tun", h.mustRead(t), h.log.all())

			e, log := newServeEngine(t, up.addr)
			setup(e)
			w := &fakeWriter{remote: udpClient(1)}
			e.ServeDNS(w, msgFor(tc.domain, dns.TypeA))
			check("server", w.msg, log.all())
		})
	}
}
