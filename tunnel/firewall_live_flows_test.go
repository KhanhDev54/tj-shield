//go:build linux

package tunnel

import (
	"context"
	"net"
	"net/netip"
	"sync/atomic"
	"testing"
	"time"

	"github.com/nqmgaming/blockads-tunnel/internal/testnet"
)

// switchFirewall blocks every app once on is set.
type switchFirewall struct{ on atomic.Bool }

func (f *switchFirewall) ShouldBlock(string) bool { return f.on.Load() }

// An app that becomes blocked loses the connections it already had, over TCP
// and UDP, and gets the network back when it is allowed again.
func TestFirewallClosesOpenFlows(t *testing.T) {
	ip := testnet.HostIPv4(t)
	echoes := map[string]netip.AddrPort{"tcp": testnet.TCPEcho(t, ip), "udp": testnet.UDPEcho(t, ip)}
	for network, echo := range echoes {
		t.Run(network, func(t *testing.T) {
			resetConnLogState()
			uidPackageCache.Clear()
			fw := &switchFirewall{}
			e, _ := newNetEngine(t)
			e.SetUIDResolver(&countingUIDResolver{uid: 10321})
			e.SetAppUidResolver(&countingPackageResolver{pkg: "com.game"})
			e.SetFirewallChecker(fw)
			e.SetFirewallEnabled(true)
			h := runEngine(t, e, true)
			open := func() (string, error) {
				conn, err := dialClient(h, network, echo)
				if err != nil {
					return "", err
				}
				t.Cleanup(func() { conn.Close() })
				return roundTrip(conn, "hello")
			}

			if got, err := open(); err != nil || got != "hello" {
				t.Fatalf("echo while allowed = %q, %v", got, err)
			}
			if n := liveFlowCount(e); n != 1 {
				t.Fatalf("%d live flows, want 1", n)
			}

			fw.on.Store(true)
			e.SetFirewallEnabled(true)
			waitUntil(t, "open flow to close", func() bool { return liveFlowCount(e) == 0 })

			fw.on.Store(false)
			e.SetFirewallEnabled(true)
			if got, err := open(); err != nil || got != "hello" {
				t.Fatalf("echo after unblocking = %q, %v", got, err)
			}
		})
	}
}

func dialClient(h *netHarness, network string, dst netip.AddrPort) (net.Conn, error) {
	if network == "udp" {
		return h.c.DialUDP(dst)
	}
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	return h.c.DialTCP(ctx, dst)
}

func liveFlowCount(e *Engine) int {
	n := 0
	e.liveFlows.Range(func(_, _ any) bool { n++; return true })
	return n
}
