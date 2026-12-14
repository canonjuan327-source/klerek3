package id.jdvbusiness.uangklereklan;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;

/** Local HTTP server that serves the supplied Uang Klerek POS website and its analysis API. */
public final class LanWebServer extends NanoHTTPD {
    private final Context context;
    private final byte[] indexHtml;
    private volatile int pageViews = 0;

    public LanWebServer(Context context, String bindAddress, int port) throws IOException {
        super(bindAddress, port);
        this.context = context.getApplicationContext();
        this.indexHtml = readAsset("index.html");
    }

    public int getPageViews() {
        return pageViews;
    }

    @Override
    public Response serve(IHTTPSession session) {
        String path = session.getUri();
        Method method = session.getMethod();
        try {
            if (Method.GET.equals(method) && ("/".equals(path) || "/index.html".equals(path))) {
                pageViews++;
                return response(Response.Status.OK, "text/html; charset=utf-8", indexHtml);
            }
            if (Method.GET.equals(method) && "/health".equals(path)) {
                return json(Response.Status.OK, "{\"ok\":true}");
            }
            if (Method.POST.equals(method) && "/api/analyze".equals(path)) {
                return analyze(session);
            }
            return response(Response.Status.NOT_FOUND, "text/plain; charset=utf-8", "Not found".getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return json(Response.Status.INTERNAL_ERROR, errorJson("Terjadi kesalahan pada server: " + safeMessage(e)));
        }
    }

    private Response analyze(IHTTPSession session) {
        Map<String, String> files = new HashMap<>();
        try {
            String contentLength = session.getHeaders().get("content-length");
            if (contentLength != null) {
                try {
                    long requestBytes = Long.parseLong(contentLength);
                    if (requestBytes > KlerekAnalyzer.MAX_UPLOAD + 1024L * 1024L) {
                        return json(Response.Status.PAYLOAD_TOO_LARGE, errorJson("Ukuran unggahan kosong atau melebihi batas."));
                    }
                } catch (NumberFormatException ignored) { }
            }
            session.parseBody(files);
            Map<String, String> params = session.getParms();
            String uploadedPath = files.get("file");
            if (uploadedPath == null || uploadedPath.trim().isEmpty()) {
                // NanoHTTPD versions may expose the temporary file via the parameter map.
                uploadedPath = params.get("file");
            }
            if (uploadedPath == null || uploadedPath.trim().isEmpty()) {
                return json(Response.Status.BAD_REQUEST, errorJson("Pilih file ZIP terlebih dahulu."));
            }
            File uploaded = new File(uploadedPath);
            if (!uploaded.isFile() || uploaded.length() == 0) {
                return json(Response.Status.BAD_REQUEST, errorJson("File ZIP tidak terbaca atau kosong."));
            }
            if (uploaded.length() > KlerekAnalyzer.MAX_UPLOAD) {
                return json(Response.Status.BAD_REQUEST, errorJson("Ukuran ZIP melebihi batas 120 MB."));
            }
            String nik = KlerekAnalyzer.normalizeNik(params.get("nik"));
            String date = params.get("date");
            String nikColumn = params.get("nik_column");
            if (nik.isEmpty()) {
                return json(Response.Status.BAD_REQUEST, errorJson("NIK harus diisi."));
            }
            if (nikColumn == null || nikColumn.trim().isEmpty()) nikColumn = "user_id";

            return json(Response.Status.OK, KlerekAnalyzer.analyze(uploaded, nik, date, nikColumn, context.getCacheDir()).toString());
        } catch (NanoHTTPD.ResponseException e) {
            return json(Response.Status.BAD_REQUEST, errorJson("Format unggahan tidak dapat dibaca: " + safeMessage(e)));
        } catch (Exception e) {
            return json(Response.Status.BAD_REQUEST, errorJson(safeMessage(e)));
        }
    }

    private byte[] readAsset(String name) throws IOException {
        try (java.io.InputStream in = context.getAssets().open(name);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }

    private Response json(Response.Status status, String body) {
        return response(status, "application/json; charset=utf-8", body.getBytes(StandardCharsets.UTF_8));
    }

    private Response response(Response.Status status, String contentType, byte[] body) {
        Response response = NanoHTTPD.newFixedLengthResponse(status, contentType,
                new java.io.ByteArrayInputStream(body), body.length);
        response.addHeader("Cache-Control", "no-store");
        response.addHeader("X-Content-Type-Options", "nosniff");
        response.addHeader("Connection", "close");
        return response;
    }

    private static String errorJson(String message) {
        org.json.JSONObject object = new org.json.JSONObject();
        try { object.put("error", message); } catch (org.json.JSONException ignored) { }
        return object.toString();
    }

    private static String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? e.getClass().getSimpleName() : message;
    }
}
