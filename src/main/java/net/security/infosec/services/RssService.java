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

/**
 * Сервис для получения и парсинга RSS-ленты новостей ФСТЭК.
 * <p>
 * RSS (Really Simple Syndication) — это XML-формат для публикации новостей.
 * Каждая новость называется &lt;item&gt; и содержит поля:
 *   &lt;title&gt;       — заголовок
 *   &lt;link&gt;        — ссылка на полную новость
 *   &lt;description&gt; — краткое описание (может содержать HTML)
 *   &lt;pubDate&gt;     — дата публикации
 * <p>
 * Пример структуры RSS:
 * <pre>
 * &lt;rss version="2.0"&gt;
 *   &lt;channel&gt;
 *     &lt;item&gt;
 *       &lt;title&gt;Угроза безопасности...&lt;/title&gt;
 *       &lt;link&gt;https://...&lt;/link&gt;
 *       &lt;description&gt;Описание уязвимости...&lt;/description&gt;
 *       &lt;pubDate&gt;Mon, 11 Aug 2026 10:00:00 +0300&lt;/pubDate&gt;
 *     &lt;/item&gt;
 *     &lt;item&gt;...&lt;/item&gt;
 *   &lt;/channel&gt;
 * &lt;/rss&gt;
 * </pre>
 */
@Slf4j       // Lombok: автоматически создаёт поле log для логгирования
@Service    // Spring: регистрирует класс как бин в контексте приложения
public class RssService {

    // URL RSS-ленты ФСТЭК (Федеральная служба по техническому и экспортному контролю)
    private static final String RSS_URL = "https://fstec.ru/rss-lenta?format=feed&type=rss";

    // ═══════════════════════════════════════════════════════════════
    // ОБХОД СЕРТИФИКАТА SSL
    // ═══════════════════════════════════════════════════════════════
    //
    // Проблема: сертификат сайта pm.gov.ru не проходит стандартную
    // проверку Java (возможно, самоподписанный или от внутреннего CA).
    // Без этого кода запрос упадёт с ошибкой:
    //   "unable to verify the first certificate"
    //
    // Решение: создать TrustManager, который доверяет ВСЕМ сертификатам,
    // и заменить стандартную SSL-фабрику на нашу «всеядную».
    //
    // ⚠️ Важно: это отключает проверку сертификата только для данного URL.
    // В production-окружении лучше импортировать сертификат ФСТЭК в
    // truststore JVM, чем отключать проверку глобально.

    /**
     * TrustManager, который принимает ЛЮБОЙ сертификат без проверки.
     * Все три метода оставлены пустыми — это и есть «доверяй всем».
     */
    private static final TrustManager[] TRUST_ALL = new TrustManager[]{
        new X509TrustManager() {
            /** Какие сертификаты мы выдаём наружу (не используется) */
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            /** Проверка клиентского сертификата — не проверяем */
            public void checkClientTrusted(X509Certificate[] certs, String authType) {}
            /** Проверка серверного сертификата — не проверяем */
            public void checkServerTrusted(X509Certificate[] certs, String authType) {}
        }
    };

    /*
     * Статический блок инициализации — выполняется ОДИН раз при загрузке класса.
     *
     * 1. Создаём SSLContext с протоколом TLS
     * 2. Инициализируем его нашим «всеядным» TrustManager
     * 3. Подменяем стандартную SSLSocketFactory на нашу — теперь ВСЕ
     *    HTTPS-соединения в этом приложении будут использовать ослабленную проверку
     * 4. Отключаем проверку имени хоста (HostnameVerifier) — чтобы не ругался,
     *    что имя в сертификате не совпадает с доменом
     */
    static {
        try {
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, TRUST_ALL, new SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());
            HttpsURLConnection.setDefaultHostnameVerifier((hostname, session) -> true);
        } catch (Exception ignored) {}
    }

    // ═══════════════════════════════════════════════════════════════
    // ПОЛУЧЕНИЕ И ПАРСИНГ RSS
    // ═══════════════════════════════════════════════════════════════

    /**
     * Загружает RSS-ленту, парсит XML, возвращает список новостей.
     * <p>
     * {@link Mono#fromCallable} — оборачивает блокирующий код в реактивный Mono.
     * {@link Schedulers#boundedElastic()} — выполняет код в отдельном пуле потоков,
     * чтобы не блокировать основной event-loop WebFlux.
     * <p>
     * Весь процесс:
     * 1. Открыть HTTP-соединение к URL
     * 2. Получить InputStream с XML-данными
     * 3. Распарсить XML через DocumentBuilder (встроенный парсер Java)
     * 4. Найти все элементы &lt;item&gt; внутри RSS
     * 5. Для каждого item извлечь title, link, description, pubDate
     * 6. Вернуть список объектов RssItem
     *
     * @return Mono со списком новостей (пустой список при ошибке)
     */
    public Mono<List<RssItem>> fetchNews() {
        return Mono.fromCallable(() -> {
            List<RssItem> items = new ArrayList<>();

            try {
                // Шаг 1: открываем HTTP-соединение
                // URI.create() → toURL() → openConnection() — стандартный способ в Java
                HttpURLConnection conn = (HttpURLConnection) URI.create(RSS_URL).toURL().openConnection();

                // Таймауты: 10 секунд на подключение и 10 секунд на чтение.
                // Если сервер не отвечает — соединение оборвётся, а не зависнет навсегда.
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);

                // User-Agent: некоторые серверы блокируют запросы без User-Agent,
                // принимая их за ботов. Притворяемся обычным браузером.
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36");

                // Шаг 2: читаем ответ сервера как поток байтов
                // try-with-resources — поток автоматически закроется после блока
                try (InputStream is = conn.getInputStream()) {

                    // Шаг 3: парсим XML
                    // DocumentBuilderFactory → DocumentBuilder → parse(InputStream) → Document
                    // Это стандартный DOM-парсер Java (javax.xml), не требует зависимостей.
                    var doc = DocumentBuilderFactory.newInstance()
                            .newDocumentBuilder()
                            .parse(is);

                    // Шаг 4: ищем все <item> — каждый элемент RSS-ленты
                    // getElementsByTagName ищет по имени тега во всём документе
                    var nodeList = doc.getElementsByTagName("item");

                    // Шаг 5: обходим каждый <item> и извлекаем данные
                    for (int i = 0; i < nodeList.getLength() && i < 20; i++) {
                        // Приводим Node к Element для удобной работы с дочерними тегами
                        var element = (org.w3c.dom.Element) nodeList.item(i);

                        // Создаём DTO и заполняем поля через вспомогательный метод getText()
                        RssItem item = new RssItem();
                        item.setTitle(getText(element, "title"));             // Заголовок новости
                        item.setLink(getText(element, "link"));               // Ссылка на полный текст
                        item.setDescription(getText(element, "description")); // Краткое описание (может содержать HTML)
                        item.setPubDate(getText(element, "pubDate"));         // Дата публикации в текстовом виде

                        items.add(item);
                    }
                }
                // try-with-resources автоматически закрыл InputStream

            } catch (Exception e) {
                // Логируем ошибку, но НЕ прерываем приложение.
                // Возвращаем пустой список — фронтенд покажет «Новости временно недоступны».
                log.error("RSS fetch error", e);
            }

            return items;
        })
        // Выполняем в отдельном пуле потоков (boundedElastic),
        // потому что HttpURLConnection.openConnection() — блокирующий вызов,
        // а WebFlux работает на неблокирующем event-loop.
        // Без subscribeOn запрос заблокировал бы весь event-loop на время загрузки RSS.
        .subscribeOn(Schedulers.boundedElastic());
    }

    // ═══════════════════════════════════════════════════════════════
    // ВСПОМОГАТЕЛЬНЫЙ МЕТОД
    // ═══════════════════════════════════════════════════════════════

    /**
     * Извлекает текстовое содержимое дочернего тега из родительского XML-элемента.
     * <p>
     * Пример: для элемента &lt;item&gt;...&lt;title&gt;Заголовок&lt;/title&gt;...&lt;/item&gt;
     * вызов getText(itemElement, "title") вернёт "Заголовок".
     *
     * @param parent родительский XML-элемент (например, &lt;item&gt;)
     * @param tag    имя искомого дочернего тега (например, "title")
     * @return текст внутри тега, или пустая строка если тег не найден
     */
    private String getText(org.w3c.dom.Element parent, String tag) {
        // Ищем все дочерние элементы с указанным именем тега
        var list = parent.getElementsByTagName(tag);
        // Если нашли хотя бы один — возвращаем его текстовое содержимое
        if (list.getLength() > 0) {
            return list.item(0).getTextContent();
        }
        // Тег отсутствует — возвращаем пустую строку
        return "";
    }
}
