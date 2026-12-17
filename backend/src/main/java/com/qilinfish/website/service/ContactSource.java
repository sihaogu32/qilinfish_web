package com.qilinfish.website.service;

import jakarta.servlet.http.HttpServletRequest;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.regex.Pattern;

/**
 * site-security B1: the key a contact-form message is counted under, the visitor's IPv4 address or the first
 * 64 bits of an IPv6 address. The address comes from CF-Connecting-IP (set by Cloudflare; cloudflared connects
 * from localhost), else from request.getRemoteAddr(). Without Cloudflare in front the header can be forged.
 */
public final class ContactSource {

    static final String HEADER = "CF-Connecting-IP";

    private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
    private static final Pattern IPV6 = Pattern.compile("[0-9A-Fa-f:.]{2,45}");

    private ContactSource() {
    }

    public static String keyOf(HttpServletRequest __request) {
        String fromHeader = __request.getHeader(HEADER);
        String key = fromHeader == null ? null : normalize(fromHeader.trim());
        if (key == null) {
            key = normalize(__request.getRemoteAddr());
        }
        return key == null ? "unknown" : key;
    }

    /** IPv4 as is; IPv6 cut to its first 64 bits; anything that is not an IP literal gives null (no DNS lookup). */
    static String normalize(String __ip) {
        if (__ip == null) return null;
        boolean v4 = IPV4.matcher(__ip).matches();
        if (v4) {
            for (String part : __ip.split("\\.")) {
                if (Integer.parseInt(part) > 255) return null;
            }
        }
        if (!v4 && !(__ip.indexOf(':') >= 0 && IPV6.matcher(__ip).matches())) return null;
        try {
            InetAddress a = InetAddress.getByName(__ip);   // a literal only, checked above
            if (a instanceof Inet6Address) {
                byte[] b = a.getAddress();
                StringBuilder s = new StringBuilder();
                for (int i = 0; i < 8; i += 2) {
                    s.append(Integer.toHexString(((b[i] & 0xff) << 8) | (b[i + 1] & 0xff))).append(':');
                }
                return s.append(":/64").toString();
            }
            return a.getHostAddress();
        } catch (Exception ex) {
            return null;
        }
    }
}
