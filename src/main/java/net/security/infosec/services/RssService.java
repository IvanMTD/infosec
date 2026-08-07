package net.security.infosec.services;

import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.RssItem;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.*;

@Slf4j
@Service
public class RssService {

    private static final String RSS_URL = "https://pm.gov.ru/ubi/vul/rss";

    private static final TrustManager[] TRUST_ALL = new TrustManager[]{
        new X509TrustManager() {
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            public void checkClientTrusted(X509Certificate[] certs, String authType) {}
            public void checkServerTrusted(X509Certificate[] certs, String authType) {}
        }
    };

    static {
        try {
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, TRUST_ALL, new SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());
            HttpsURLConnection.setDefaultHostnameVerifier((hostname, session) -> true);
        } catch (Exception ignored) {}
    }

    public Mono<List<RssItem>> fetchNews() {
        return Mono.fromCallable(() -> {
            List<RssItem> items = new ArrayList<>();
            try {
                HttpURLConnection conn = (HttpURLConnection) URI.create(RSS_URL).toURL().openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                try (InputStream is = conn.getInputStream()) {
                    var doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(is);
                    var nodeList = doc.getElementsByTagName("item");
                    for (int i = 0; i < nodeList.getLength(); i++) {
                        var element = (org.w3c.dom.Element) nodeList.item(i);
                        RssItem item = new RssItem();
                        item.setTitle(getText(element, "title"));
                        item.setLink(getText(element, "link"));
                        item.setDescription(getText(element, "description"));
                        item.setPubDate(getText(element, "pubDate"));
                        items.add(item);
                    }
                }
            } catch (Exception e) {
                log.error("RSS fetch error", e);
            }
            return items;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    private String getText(org.w3c.dom.Element parent, String tag) {
        var list = parent.getElementsByTagName(tag);
        if (list.getLength() > 0) {
            return list.item(0).getTextContent();
        }
        return "";
    }
}
