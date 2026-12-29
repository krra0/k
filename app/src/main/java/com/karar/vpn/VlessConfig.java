package com.karar.vpn;

import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

public class VlessConfig {

    static String decode(String value) throws Exception {
        return URLDecoder.decode(value, "UTF-8");
    }

    static String param(Uri uri, String key, String fallback) {
        String value = uri.getQueryParameter(key);
        return value == null ? fallback : value;
    }

    public static String build(String link) throws Exception {

        Uri uri = Uri.parse(link.trim());

        if (!"vless".equalsIgnoreCase(uri.getScheme()))
            throw new Exception("الرابط ليس VLESS");

        String uuid = uri.getUserInfo();
        String host = uri.getHost();
        int port = uri.getPort();

        if (uuid == null || host == null || port < 1)
            throw new Exception("بيانات السيرفر غير مكتملة");

        String security = param(uri, "security", "none");
        if (security == null || security.isEmpty()) security = "none";
        String network = param(uri, "type", "tcp");

        if (!network.equals("tcp") && !network.equals("ws"))
            throw new Exception("نوع الاتصال غير مدعوم حالياً: " + network);

        JSONObject user = new JSONObject();
        user.put("id", uuid);
        user.put("encryption", "none");

        String flow = param(uri, "flow", "");
        if (!flow.isEmpty())
            user.put("flow", flow);

        JSONObject server = new JSONObject();
        server.put("address", host);
        server.put("port", port);
        server.put("users", new JSONArray().put(user));

        JSONObject settings = new JSONObject();
        settings.put("vnext", new JSONArray().put(server));

        JSONObject stream = new JSONObject();
        stream.put("network", network);
        stream.put("security", security);

        if ("reality".equals(security)) {

            JSONObject reality = new JSONObject();
            reality.put("serverName", param(uri, "sni", host));
            reality.put("fingerprint", param(uri, "fp", "chrome"));
            reality.put("publicKey", param(uri, "pbk", ""));
            reality.put("shortId", param(uri, "sid", ""));
            reality.put("spiderX", param(uri, "spx", "/"));

            if (reality.getString("publicKey").isEmpty())
                throw new Exception("مفتاح REALITY غير موجود");

            stream.put("realitySettings", reality);

        } else if ("tls".equals(security)) {

            JSONObject tls = new JSONObject();
            tls.put("serverName", param(uri, "sni", host));
            tls.put("fingerprint", param(uri, "fp", "chrome"));
            stream.put("tlsSettings", tls);

        } else if (!"none".equals(security)) {
            throw new Exception("نوع التشفير غير مدعوم: " + security);
        }

        if ("ws".equals(network)) {

            JSONObject ws = new JSONObject();
            ws.put("path", param(uri, "path", "/"));

            String wsHost = param(uri, "host", "");
            if (!wsHost.isEmpty()) {
                JSONObject headers = new JSONObject();
                headers.put("Host", wsHost);
                ws.put("headers", headers);
            }

            stream.put("wsSettings", ws);
        }

        JSONObject outbound = new JSONObject();
        outbound.put("tag", "proxy");
        outbound.put("protocol", "vless");
        outbound.put("settings", settings);
        outbound.put("streamSettings", stream);

        JSONObject direct = new JSONObject();
        direct.put("tag", "direct");
        direct.put("protocol", "freedom");
        direct.put("settings", new JSONObject());

        JSONObject tunSettings = new JSONObject();
        tunSettings.put("name", "xray0");
        tunSettings.put("mtu", 1500);
        tunSettings.put("userLevel", 0);

        JSONObject inbound = new JSONObject();
        inbound.put("tag", "tun-in");
        inbound.put("port", 0);
        inbound.put("protocol", "tun");
        inbound.put("settings", tunSettings);

        JSONObject sniffing = new JSONObject();
        sniffing.put("enabled", true);
        sniffing.put("destOverride",
            new JSONArray().put("http").put("tls"));
        inbound.put("sniffing", sniffing);

        JSONObject config = new JSONObject();
        config.put("log", new JSONObject().put("loglevel", "warning"));
        config.put("inbounds", new JSONArray().put(inbound));
        config.put("outbounds", new JSONArray()
            .put(outbound).put(direct));

        return config.toString();
    }
}
