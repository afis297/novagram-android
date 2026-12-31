package org.telegram.ui.web;


import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.AsyncTask;

import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.Utilities;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

public class HttpGetBitmapTask extends AsyncTask<String, Void, Bitmap> {

    // See HttpGetTask -- HttpURLConnection defaults to an infinite timeout
    // otherwise.
    private static final int CONNECT_TIMEOUT_MS = 4000;
    private static final int READ_TIMEOUT_MS = 6000;
    private static final int MAX_IMAGE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_DIMENSION = 1024;

    private final HashMap<String, String> headers = new HashMap<>();
    private final Utilities.Callback<Bitmap> callback;
    private Exception exception;

    public HttpGetBitmapTask(Utilities.Callback<Bitmap> callback) {
        this.callback = callback;
    }

    public HttpGetBitmapTask setHeader(String key, String value) {
        headers.put(key, value);
        return this;
    }

    @Override
    protected Bitmap doInBackground(String... params) {
        String urlString = params[0];

        try {
            URL url = new URL(urlString);
            HttpURLConnection urlConnection = (HttpURLConnection) url.openConnection();
            urlConnection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            urlConnection.setReadTimeout(READ_TIMEOUT_MS);
            for (Map.Entry<String, String> e : headers.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) continue;
                urlConnection.setRequestProperty(e.getKey(), e.getValue());
            }
            urlConnection.setRequestMethod("GET");
            urlConnection.setDoInput(true);

            int statusCode = urlConnection.getResponseCode();
            try {
                if (statusCode < 200 || statusCode >= 300) {
                    return null;
                }
                String contentType = urlConnection.getContentType();
                if (contentType != null && contentType.toLowerCase(java.util.Locale.ROOT).contains("svg")) {
                    // Reject untrusted SVG payloads over HTTP to avoid parser abuse/OOM.
                    return null;
                }
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                try (BufferedInputStream in = new BufferedInputStream(urlConnection.getInputStream())) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        if (out.size() + n > MAX_IMAGE_BYTES) {
                            return null;
                        }
                        out.write(buf, 0, n);
                    }
                }
                byte[] bytes = out.toByteArray();
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    return null;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                int sample = 1;
                while (bounds.outWidth / sample > MAX_DIMENSION || bounds.outHeight / sample > MAX_DIMENSION) {
                    sample *= 2;
                }
                opts.inSampleSize = sample;
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
            } finally {
                urlConnection.disconnect();
            }
        } catch (Exception e) {
            this.exception = e;
            return null;
        }
    }

    @Override
    protected void onPostExecute(Bitmap result) {
        if (callback != null) {
            if (exception == null) {
                callback.run(result);
            } else {
                callback.run(null);
            }
        }
    }
}
