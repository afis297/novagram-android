package org.telegram.novagram;

import org.json.JSONException;
import org.json.JSONObject;

public class NovagramServer {
    public String id;
    public String name;
    public String host;
    public int port;
    public String description = "";
    public String rsaPublicKey = "";
    public long rsaKeyFingerprint = 0;
    public String logoPath = "";
    public boolean isOfficial;
    public boolean isTelegram;
    public boolean multiDc;
    public int mainDcId;

    public int effectiveMainDcId() {
        if (mainDcId > 0) return mainDcId;
        return multiDc ? 2 : 1;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("name", name);
        obj.put("host", host);
        obj.put("port", port);
        if (description != null && !description.isEmpty()) obj.put("description", description);
        if (rsaPublicKey != null && !rsaPublicKey.isEmpty()) obj.put("rsaPublicKey", rsaPublicKey);
        if (rsaKeyFingerprint != 0) obj.put("rsaKeyFingerprint", rsaKeyFingerprint);
        if (logoPath != null && !logoPath.isEmpty()) obj.put("logoPath", logoPath);
        if (multiDc) obj.put("multiDc", true);
        if (mainDcId > 0) obj.put("mainDcId", mainDcId);
        return obj;
    }

    public static NovagramServer fromJson(JSONObject obj) throws JSONException {
        NovagramServer s = new NovagramServer();
        s.id = obj.getString("id");
        s.name = obj.getString("name");
        s.host = obj.getString("host");
        s.port = obj.getInt("port");
        s.description = obj.optString("description", "");
        s.rsaPublicKey = obj.optString("rsaPublicKey", "");
        s.rsaKeyFingerprint = obj.optLong("rsaKeyFingerprint", 0L);
        s.logoPath = obj.optString("logoPath", "");
        s.isOfficial = false;
        s.multiDc = obj.optBoolean("multiDc", false);
        s.mainDcId = obj.optInt("mainDcId", 0);
        return s;
    }
}
