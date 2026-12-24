package com.amuryllis.teamflow_backend.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Where a request really comes from.
 *
 * <p>In production the backend only listens on the machine itself, behind the Cloudflare tunnel,
 * directly or through the nginx of the web. Cloudflare writes CF-Connecting-IP and rejects whoever
 * sends their own. X-Forwarded-For and X-Real-IP are not used: a visitor can write the first, and
 * the second is only the address of the proxy.
 */
public final class ClientAddress {

  private static final String HEADER = "CF-Connecting-IP";
  // Never a host name: looking one up would leave the decision to a DNS server.
  private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
  private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:.]*:[0-9a-fA-F:.]*");

  private ClientAddress() {}

  /** Empty when only the address of a proxy is known, which everybody shares. */
  public static Optional<String> of(HttpServletRequest request) {
    Optional<InetAddress> peer = parse(request.getRemoteAddr());
    if (peer.isEmpty()) {
      return Optional.empty();
    }
    if (!isInternal(peer.get())) {
      // Whoever connects directly could write any header.
      return Optional.of(key(peer.get()));
    }
    List<String> values = Collections.list(request.getHeaders(HEADER));
    return values.size() == 1 ? parse(values.getFirst()).map(ClientAddress::key) : Optional.empty();
  }

  private static Optional<InetAddress> parse(String text) {
    if (text == null || !(IPV4.matcher(text).matches() || IPV6.matcher(text).matches())) {
      return Optional.empty();
    }
    try {
      return Optional.of(InetAddress.getByName(text));
    } catch (UnknownHostException e) {
      return Optional.empty();
    }
  }

  private static boolean isInternal(InetAddress address) {
    byte[] bytes = address.getAddress();
    boolean isUniqueLocal = bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc;
    return address.isLoopbackAddress()
        || address.isSiteLocalAddress()
        || address.isLinkLocalAddress()
        || isUniqueLocal;
  }

  /** One IPv6 customer has a whole /64: changing address inside it is still the same person. */
  private static String key(InetAddress address) {
    byte[] bytes = address.getAddress();
    if (bytes.length == 4) {
      return address.getHostAddress();
    }
    StringBuilder prefix = new StringBuilder();
    for (int i = 0; i < 8; i++) {
      prefix.append("%02x".formatted(bytes[i]));
    }
    return prefix + "/64";
  }
}
