package tunnel

import "io"

// admitFlow applies the per-app firewall to a new full-tunnel flow. A refused
// flow is closed. An allowed one is remembered until release is called, so
// closeFirewalledFlows can end it if the app is blocked later.
func (e *Engine) admitFlow(conn io.Closer, flow flowID, protocol int) (release func(), ok bool) {
	verdict := e.flowFirewallVerdict(flow, protocol)
	if verdict.blocked {
		_ = conn.Close()
		return nil, false
	}
	if verdict.pkg == "" {
		return func() {}, true
	}
	e.liveFlows.Store(conn, verdict.pkg)
	return func() { e.liveFlows.Delete(conn) }, true
}

// closeFirewalledFlows ends open flows of apps the firewall blocks now.
func (e *Engine) closeFirewalledFlows() {
	checker := e.firewallChecker
	if checker == nil {
		return
	}
	verdicts := make(map[string]bool)
	closed := 0
	e.liveFlows.Range(func(conn, pkg any) bool {
		app := pkg.(string)
		blocked, known := verdicts[app]
		if !known {
			blocked = checker.ShouldBlock(app)
			verdicts[app] = blocked
		}
		if blocked {
			_ = conn.(io.Closer).Close()
			closed++
		}
		return true
	})
	if closed > 0 {
		logf("Firewall: closed %d open flows of blocked apps", closed)
	}
}
