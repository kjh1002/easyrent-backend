package com.easyrent.backend.global.config;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import javax.naming.Context;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.conn.DnsResolver;

@Slf4j
class KmsDnsResolver implements DnsResolver {

  private static final int MAX_ALIAS_DEPTH = 4;

  interface Lookup {
    InetAddress[] resolve(String host) throws UnknownHostException;
  }

  private final Lookup system;
  private final Lookup authoritative;

  KmsDnsResolver() {
    this(InetAddress::getAllByName, KmsDnsResolver::lookupAuthoritative);
  }

  KmsDnsResolver(Lookup system, Lookup authoritative) {
    this.system = system;
    this.authoritative = authoritative;
  }

  @Override
  public InetAddress[] resolve(String host) throws UnknownHostException {
    try {
      return system.resolve(host);
    } catch (UnknownHostException e) {
      InetAddress[] addresses = authoritative.resolve(host);
      log.warn("시스템 DNS 가 {} 를 찾지 못해 권한 네임서버에 직접 물어 주소를 얻었습니다.", host);
      return addresses;
    }
  }

  static InetAddress[] lookupAuthoritative(String host) throws UnknownHostException {
    for (String zone = parent(host); zone.contains("."); zone = parent(zone)) {
      List<String> servers = values(query("dns:", zone, true, "NS"), "NS");
      for (String server : servers) {
        List<String> ips = addressesAt(stripDot(server), host, 0);
        if (!ips.isEmpty()) {
          InetAddress[] addresses = new InetAddress[ips.size()];
          for (int i = 0; i < addresses.length; i++) {
            addresses[i] =
                InetAddress.getByAddress(host, InetAddress.getByName(ips.get(i)).getAddress());
          }
          return addresses;
        }
      }
      if (!servers.isEmpty()) {
        break;
      }
    }
    throw new UnknownHostException(host);
  }

  private static List<String> addressesAt(String server, String name, int depth) {
    Attributes attributes = query("dns://" + server, name, false, "A", "CNAME");
    List<String> ips = values(attributes, "A");
    if (!ips.isEmpty() || depth >= MAX_ALIAS_DEPTH) {
      return ips;
    }
    List<String> aliases = values(attributes, "CNAME");
    return aliases.isEmpty() ? ips : addressesAt(server, stripDot(aliases.get(0)), depth + 1);
  }

  private static Attributes query(
      String providerUrl, String name, boolean recursion, String... types) {
    Hashtable<String, String> env = new Hashtable<>();
    env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.dns.DnsContextFactory");
    env.put(Context.PROVIDER_URL, providerUrl);
    env.put("com.sun.jndi.dns.recursion", String.valueOf(recursion));
    env.put("com.sun.jndi.dns.timeout.initial", "1500");
    env.put("com.sun.jndi.dns.timeout.retries", "1");
    DirContext context = null;
    try {
      context = new InitialDirContext(env);
      return context.getAttributes(name, types);
    } catch (NamingException e) {
      return null;
    } finally {
      if (context != null) {
        try {
          context.close();
        } catch (NamingException ignored) {
          log.debug("DNS 컨텍스트 닫기 실패");
        }
      }
    }
  }

  private static List<String> values(Attributes attributes, String type) {
    List<String> result = new ArrayList<>();
    Attribute attribute = attributes == null ? null : attributes.get(type);
    if (attribute == null) {
      return result;
    }
    try {
      NamingEnumeration<?> all = attribute.getAll();
      while (all.hasMore()) {
        result.add(String.valueOf(all.next()));
      }
    } catch (NamingException e) {
      result.clear();
    }
    return result;
  }

  private static String parent(String name) {
    int dot = name.indexOf('.');
    return dot < 0 ? "" : name.substring(dot + 1);
  }

  private static String stripDot(String name) {
    return name.endsWith(".") ? name.substring(0, name.length() - 1) : name;
  }
}
