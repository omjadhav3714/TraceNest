
package com.tracenest.backend.security;

import com.tracenest.backend.exception.InvalidMonitorUrlException;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

@Component
public class UrlSafetyValidator {

    public void validate(String rawUrl) {

        if (rawUrl == null || rawUrl.isBlank()) {
            throw new InvalidMonitorUrlException("URL cannot be empty");
        }

        final URI uri;

        try {
            uri = URI.create(rawUrl.trim()).normalize();
        } catch (IllegalArgumentException ex) {
            throw new InvalidMonitorUrlException("Invalid URL format");
        }

        String scheme = uri.getScheme();

        if (scheme == null ||
                !(scheme.equalsIgnoreCase("http")
                || scheme.equalsIgnoreCase("https"))) {
            throw new InvalidMonitorUrlException(
                    "Only HTTP and HTTPS URLs are allowed");
        }

        if (uri.getHost() == null ||
                uri.getRawUserInfo() != null ||
                uri.getFragment() != null) {
            throw new InvalidMonitorUrlException(
                    "Invalid URL host or URL components");
        }

        String host = uri.getHost().toLowerCase(Locale.ROOT);

        if (host.equals("localhost")
                || host.endsWith(".localhost")
                || host.endsWith(".local")
                || host.endsWith(".internal")
                || host.endsWith(".test")
                || host.endsWith(".invalid")
                || host.endsWith(".example")) {
            throw new InvalidMonitorUrlException(
                    "Local and reserved hostnames are not allowed");
        }

        int port = uri.getPort();

        if (port != -1 && port != 80 && port != 443) {
            throw new InvalidMonitorUrlException(
                    "Only ports 80 and 443 are allowed");
        }

       resolvePublicAddresses(host);
    }

public InetAddress[] resolvePublicAddresses(String host) {

    try {
        InetAddress[] addresses = InetAddress.getAllByName(host);

        if (addresses.length == 0) {
            throw new InvalidMonitorUrlException(
                    "Host did not resolve to an IP address");
        }

        for (InetAddress address : addresses) {
            if (!isPublicAddress(address)) {
                throw new InvalidMonitorUrlException(
                        "URL resolves to a private or restricted IP address");
            }
        }

        return addresses;

    } catch (UnknownHostException ex) {
        throw new InvalidMonitorUrlException(
                "Unable to resolve the URL hostname");
    }
}
    
private boolean isPublicAddress(InetAddress address) {

    if (address.isAnyLocalAddress()
            || address.isLoopbackAddress()
            || address.isLinkLocalAddress()
            || address.isSiteLocalAddress()
            || address.isMulticastAddress()) {
        return false;
    }

    byte[] bytes = address.getAddress();

    if (address instanceof Inet4Address) {

        // Reject non-public and special-purpose IPv4 ranges.
        return !isIpv4InRange(bytes, 0, 0, 0, 0, 8)
                && !isIpv4InRange(bytes, 10, 0, 0, 0, 8)
                && !isIpv4InRange(bytes, 100, 64, 0, 0, 10)
                && !isIpv4InRange(bytes, 127, 0, 0, 0, 8)
                && !isIpv4InRange(bytes, 169, 254, 0, 0, 16)
                && !isIpv4InRange(bytes, 172, 16, 0, 0, 12)
                && !isIpv4InRange(bytes, 192, 0, 0, 0, 24)
                && !isIpv4InRange(bytes, 192, 0, 2, 0, 24)
                && !isIpv4InRange(bytes, 192, 88, 99, 0, 24)
                && !isIpv4InRange(bytes, 192, 168, 0, 0, 16)
                && !isIpv4InRange(bytes, 198, 18, 0, 0, 15)
                && !isIpv4InRange(bytes, 198, 51, 100, 0, 24)
                && !isIpv4InRange(bytes, 203, 0, 113, 0, 24)
                && !isIpv4InRange(bytes, 224, 0, 0, 0, 4)
                && !isIpv4InRange(bytes, 240, 0, 0, 0, 4);
    }

    if (address instanceof Inet6Address) {

        // Allow only IPv6 global unicast space: 2000::/3.
        if ((bytes[0] & 0xE0) != 0x20) {
            return false;
        }

        // Reject IETF protocol assignment space: 2001::/23.
        if (bytes[0] == 0x20
                && bytes[1] == 0x01
                && bytes[2] == 0
                && (bytes[3] & 0x80) == 0) {
            return false;
        }

        // Reject documentation range: 2001:db8::/32.
        if (bytes[0] == 0x20
                && bytes[1] == 0x01
                && bytes[2] == 0x0D
                && (bytes[3] & 0xFF) == 0xB8) {
            return false;
        }

        // Reject 6to4 transition addresses: 2002::/16.
        if (bytes[0] == 0x20 && bytes[1] == 0x02) {
            return false;
        }

        // Reject documentation range: 3fff::/20.
        if ((bytes[0] & 0xFF) == 0x3F
                && (bytes[1] & 0xF0) == 0xF0) {
            return false;
        }

        return true;
    }

    return false;
}

private boolean isIpv4InRange(
        byte[] address,
        int a,
        int b,
        int c,
        int d,
        int prefixLength) {

    int addressValue =
            ((address[0] & 0xFF) << 24)
            | ((address[1] & 0xFF) << 16)
            | ((address[2] & 0xFF) << 8)
            | (address[3] & 0xFF);

    int networkValue =
            (a << 24) | (b << 16) | (c << 8) | d;

    int mask = (int) (0xFFFFFFFFL << (32 - prefixLength));

    return (addressValue & mask) == (networkValue & mask);
}

}
