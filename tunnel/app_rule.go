package tunnel

// AppRuleAllowKeepSecurity is an AppDomainChecker result: let the domain through
// for this app (ad lists and custom rules are skipped) unless a security list
// blocks it. Game Mode uses it for its short "unblock" so a rewarded ad can load
// while malware and phishing domains stay blocked.
const AppRuleAllowKeepSecurity = 2
