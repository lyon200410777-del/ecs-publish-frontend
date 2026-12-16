package sanitize

import (
	"errors"
	"net/netip"
	"regexp"
	"strings"
)

var (
	keyHeader     = regexp.MustCompile(`-----BEGIN [A-Z0-9 -]*PRIVATE KEY( BLOCK)?-----`)
	token         = regexp.MustCompile(`ghp_|github_pat_|AKIA|LTAI|\bsk-`)
	email         = regexp.MustCompile(`(?i)[a-z0-9._%+-]+@([a-z0-9-]+(?:\.[a-z0-9-]+)+)`)
	ipv4          = regexp.MustCompile(`\b[0-9]{1,3}(?:\.[0-9]{1,3}){3}\b`)
	documentation = []netip.Prefix{
		netip.MustParsePrefix("192.0.2.0/24"),
		netip.MustParsePrefix("198.51.100.0/24"),
		netip.MustParsePrefix("203.0.113.0/24"),
	}
)

// 只报告问题类型，避免把敏感原文再次写入 CI 日志。
func Check(text string) error {
	if keyHeader.MatchString(text) {
		return errors.New("private key header")
	}
	if token.MatchString(text) {
		return errors.New("credential prefix")
	}
	for _, match := range email.FindAllStringSubmatch(text, -1) {
		switch strings.ToLower(match[1]) {
		case "example.com", "example.org", "example.net", "users.noreply.github.com":
		default:
			return errors.New("non-placeholder email")
		}
	}
	for _, literal := range ipv4.FindAllString(text, -1) {
		ip, err := netip.ParseAddr(literal)
		if err == nil && !allowedIP(ip) {
			return errors.New("public IPv4 address")
		}
	}
	return nil
}

func allowedIP(ip netip.Addr) bool {
	if ip.IsLoopback() || ip.IsPrivate() || ip.IsUnspecified() || ip.String() == "255.255.255.255" {
		return true
	}
	for _, block := range documentation {
		if block.Contains(ip) {
			return true
		}
	}
	return false
}
