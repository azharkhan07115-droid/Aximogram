package app.exteraless.status;

import org.json.JSONObject;

import java.net.URI;
import java.util.Locale;

/** Immutable endpoint discovery document. Backend locations never live in the APK. */
public final class AxiomEndpointConfig {
    public final boolean enabled;
    public final String apiBaseUrl;
    public final String policyPublicKey;

    public AxiomEndpointConfig(boolean enabled, String apiBaseUrl, String policyPublicKey) {
        this.enabled = enabled;
        this.apiBaseUrl = apiBaseUrl;
        this.policyPublicKey = policyPublicKey;
    }

    public AxiomEndpointConfig withEnabled(boolean value) {
        return new AxiomEndpointConfig(value, apiBaseUrl, policyPublicKey);
    }

    public boolean sameEndpoint(AxiomEndpointConfig other) {
        return other != null && apiBaseUrl.equals(other.apiBaseUrl)
                && policyPublicKey.equals(other.policyPublicKey);
    }

    public boolean matchesHealth(String document) {
        if (document == null || document.length() > 16_384 || apiBaseUrl.isEmpty()) return false;
        try {
            final JSONObject object = new JSONObject(document);
            final Object version = object.opt("api_version");
            return Boolean.TRUE.equals(object.opt("ok"))
                    && "Axiomgram Control Center".equals(object.optString("service"))
                    && version instanceof Number && ((Number) version).doubleValue() == 1.0
                    && policyPublicKey.equals(object.optString("policy_public_key"));
        } catch (Exception ignored) {
            return false;
        }
    }

    public static AxiomEndpointConfig parse(String document, AxiomEndpointConfig previous) {
        if (document == null || document.length() > 16_384) {
            return null;
        }
        final AxiomEndpointConfig fallback = previous != null
                ? previous : new AxiomEndpointConfig(true, "", "");
        final String value = document.trim();
        if ("true".equals(value) || "false".equals(value)) {
            return fallback.withEnabled("true".equals(value));
        }
        try {
            if (!value.startsWith("{")) {
                return null;
            }
            final JSONObject object = new JSONObject(value);
            final Object schema = object.opt("schema_version");
            if (!(schema instanceof Number) || ((Number) schema).doubleValue() != 1.0) {
                return null;
            }
            final Object active = object.opt("enabled");
            if (!(active instanceof Boolean)) {
                return null;
            }
            if (!object.has("api_base_url")) {
                return fallback.withEnabled((Boolean) active);
            }
            final Object rawUrl = object.opt("api_base_url");
            final Object rawKey = object.opt("policy_public_key");
            if (!(rawUrl instanceof String) || !(rawKey instanceof String)) {
                return null;
            }
            final String endpoint = normalizeEndpoint((String) rawUrl);
            final String key = ((String) rawKey).trim();
            if (endpoint == null || !key.matches("[A-Za-z0-9+/]{43}=")) {
                return null;
            }
            return new AxiomEndpointConfig((Boolean) active, endpoint, key);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String normalizeEndpoint(String address) {
        if (address == null || address.length() > 2048 || !address.equals(address.trim())) {
            return null;
        }
        try {
            final URI uri = new URI(address);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || uri.getPort() == 0 || uri.getPort() > 65535) {
                return null;
            }
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            if (host.startsWith("[")) host = host.substring(1, host.length() - 1);
            if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                    || host.endsWith(".internal") || host.endsWith(".") || host.indexOf('%') >= 0) {
                return null;
            }
            if (host.indexOf(':') >= 0) {
                // Limit literal IPv6 addresses to global unicast, excluding documentation space.
                if (!(host.startsWith("2") || host.startsWith("3")) || host.startsWith("2001:db8:")) {
                    return null;
                }
            } else if (host.matches("[0-9.]+")) {
                final String[] parts = host.split("\\.", -1);
                if (parts.length != 4) return null;
                final int[] octets = new int[4];
                for (int i = 0; i < parts.length; i++) {
                    if (parts[i].isEmpty() || parts[i].length() > 3
                            || parts[i].length() > 1 && parts[i].startsWith("0")) return null;
                    octets[i] = Integer.parseInt(parts[i]);
                    if (octets[i] > 255) return null;
                }
                final int a = octets[0], b = octets[1], c = octets[2];
                if (a == 0 || a == 10 || a == 127 || a >= 224
                        || a == 169 && b == 254 || a == 172 && b >= 16 && b <= 31
                        || a == 192 && (b == 168 || b == 0)
                        || a == 100 && b >= 64 && b <= 127
                        || a == 198 && (b == 18 || b == 19 || b == 51 && c == 100)
                        || a == 203 && b == 0 && c == 113) return null;
            } else if (host.indexOf('.') < 0 || !host.matches("[a-z0-9.-]+")) {
                return null;
            }
            final String path = uri.getPath();
            if (path != null) {
                for (String segment : path.split("/", -1)) {
                    if (segment.equals("..") || segment.equals(".")) return null;
                }
            }
            String result = uri.toASCIIString();
            while (result.endsWith("/")) result = result.substring(0, result.length() - 1);
            return result;
        } catch (Exception ignored) {
            return null;
        }
    }

    public String toJson() {
        try {
            final JSONObject object = new JSONObject();
            object.put("schema_version", 1);
            object.put("enabled", enabled);
            if (!apiBaseUrl.isEmpty()) {
                object.put("api_base_url", apiBaseUrl);
                object.put("policy_public_key", policyPublicKey);
            }
            return object.toString();
        } catch (Exception ignored) {
            return enabled ? "true" : "false";
        }
    }
}
