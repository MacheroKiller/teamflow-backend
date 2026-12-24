package com.amuryllis.teamflow_backend.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientAddressTest {

  private static final String HEADER = "CF-Connecting-IP";

  @ParameterizedTest
  @ValueSource(strings = {"127.0.0.1", "172.18.0.1", "10.0.0.4", "192.168.1.9", "::1", "fd00::2"})
  void behindTheProxy_itIsTheAddressThatCloudflareSaw(String proxy) {
    var request = from(proxy);
    request.addHeader(HEADER, "203.0.113.7");
    assertThat(ClientAddress.of(request)).contains("203.0.113.7");
  }

  @Test
  void whoeverConnectsDirectly_cannotChooseTheirAddress() {
    var request = from("198.51.100.20");
    request.addHeader(HEADER, "203.0.113.7");
    assertThat(ClientAddress.of(request)).contains("198.51.100.20");
  }

  @Test
  void otherHeaders_areIgnored() {
    var request = from("172.18.0.1");
    request.addHeader("X-Forwarded-For", "1.1.1.1");
    request.addHeader("X-Real-IP", "2.2.2.2");
    request.addHeader("True-Client-IP", "3.3.3.3");
    request.addHeader("Forwarded", "for=4.4.4.4");
    assertThat(ClientAddress.of(request)).as("the proxy is not a client").isEmpty();

    request.addHeader(HEADER, "203.0.113.7");
    assertThat(ClientAddress.of(request)).contains("203.0.113.7");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "localhost", "example.com", "1.2.3.4, 5.6.7.8", "999.1.1.1", ":::"})
  void invalidHeader_isNoAddress(String value) {
    var request = from("127.0.0.1");
    request.addHeader(HEADER, value);
    assertThat(ClientAddress.of(request)).isEmpty();
  }

  @Test
  void repeatedHeader_isNoAddress() {
    var request = from("127.0.0.1");
    request.addHeader(HEADER, "203.0.113.7");
    request.addHeader(HEADER, "203.0.113.8");
    assertThat(ClientAddress.of(request)).isEmpty();
  }

  @Test
  void ipv6_isGroupedByCustomer() {
    assertThat(ipv6("2001:db8:1:2::1")).isEqualTo(ipv6("2001:db8:1:2:ffff::9"));
    assertThat(ipv6("2001:db8:1:2::1")).isNotEqualTo(ipv6("2001:db8:1:3::1"));
  }

  private static String ipv6(String address) {
    var request = from("127.0.0.1");
    request.addHeader(HEADER, address);
    return ClientAddress.of(request).orElseThrow();
  }

  private static MockHttpServletRequest from(String address) {
    var request = new MockHttpServletRequest();
    request.setRemoteAddr(address);
    return request;
  }
}
