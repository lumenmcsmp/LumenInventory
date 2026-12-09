package dev.lumenmc.inventory.tracker.panel;

import dev.lumenmc.inventory.tracker.logic.ContainerRecord;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Reads the warehouse of a LumenMC panel with a personal token ({@code Authorization: Bearer slc_...}). Read-only: only GET. */
public final class HttpWarehouseSource implements WarehouseSource {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String baseUrl;
    private final String token;

    public HttpWarehouseSource(String baseUrl, String token) {
        this.baseUrl = normalizeUrl(baseUrl);
        this.token = token == null ? "" : token.strip();
    }

    /**
     * Trims, drops trailing slashes. Returns "" unless it is a well-formed https address, or an http one that stays on this machine or
     * the local network (the token travels in clear text over http). No credentials in the address.
     */
    public static String normalizeUrl(String url) {
        if (url == null) return "";
        String u = url.strip().replaceAll("/+$", "");
        URI uri;
        try {
            uri = new URI(u);
        } catch (URISyntaxException e) {
            return "";
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        if (host == null || host.isEmpty() || uri.getUserInfo() != null) return "";
        if (scheme.equals("https")) return u;
        return scheme.equals("http") && isLocalHost(host) ? u : "";
    }

    /** localhost, loopback, private IPv4 ranges, Tailscale (100.64/10), link-local, single-label names and .local/.lan/.internal names. */
    static boolean isLocalHost(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        if (h.startsWith("[") && h.endsWith("]")) h = h.substring(1, h.length() - 1);
        if (h.equals("localhost") || h.equals("::1") || h.endsWith(".localhost")) return true;
        if (h.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            String[] p = h.split("\\.");
            int a = Integer.parseInt(p[0]), b = Integer.parseInt(p[1]);
            if (a > 255 || b > 255 || Integer.parseInt(p[2]) > 255 || Integer.parseInt(p[3]) > 255) return false;
            return a == 127 || a == 10 || a == 192 && b == 168 || a == 172 && b >= 16 && b <= 31 || a == 169 && b == 254 || a == 100 && b >= 64 && b <= 127;
        }
        if (h.contains(":")) return h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd");
        return !h.contains(".") || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".internal") || h.endsWith(".home.arpa");
    }

    public boolean usable() { return !baseUrl.isEmpty() && !token.isEmpty() && token.indexOf(' ') < 0; }

    @Override
    public CompletableFuture<List<ContainerRecord>> fetch() {
        if (!usable()) return CompletableFuture.failedFuture(new IllegalStateException("panel url or token missing"));
        HttpRequest req;
        try {
            req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/warehouse")).timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + token)
                    .header("User-Agent", "LumenInventory (fabric mod)")
                    .header("Accept", "application/json").GET().build();
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(new IllegalStateException("bad panel address"));
        }
        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).thenApply(r -> {
            if (r.statusCode() == 401) throw new IllegalStateException("401: token rejected or expired");
            if (r.statusCode() / 100 != 2) throw new IllegalStateException("HTTP " + r.statusCode());
            return PanelParser.parse(r.body(), System.currentTimeMillis());
        });
    }
}
