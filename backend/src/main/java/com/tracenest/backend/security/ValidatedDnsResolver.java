
package com.tracenest.backend.security;

import org.apache.hc.client5.http.DnsResolver;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;

@Component
public class ValidatedDnsResolver implements DnsResolver {

    private final UrlSafetyValidator urlSafetyValidator;

    public ValidatedDnsResolver(UrlSafetyValidator urlSafetyValidator) {
        this.urlSafetyValidator = urlSafetyValidator;
    }

    @Override
    public InetAddress[] resolve(String host) throws UnknownHostException {
        return urlSafetyValidator.resolvePublicAddresses(host);
    }

    @Override
    public String resolveCanonicalHostname(String host)
            throws UnknownHostException {
        // Avoid performing another DNS lookup.
        return host;
    }
}
