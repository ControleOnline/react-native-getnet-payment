package com.controleonline.pos.getnet.payment;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import com.facebook.react.bridge.ReadableMap;
import org.json.JSONArray;
import org.json.JSONObject;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

final class SplitPayment {
    private SplitPayment() {}

    static Intent intent(Activity activity, ReadableMap params) throws Exception {
        ApplicationInfo app = activity.getPackageManager().getApplicationInfo(
                activity.getPackageName(), PackageManager.GET_META_DATA);
        require(app.metaData != null && "1".equals(String.valueOf(app.metaData.get("priority_pay"))),
                "Getnet split requires priority_pay=1");
        String type = params.getString("paymentType");
        require("credit".equals(type) || "debit".equals(type), "Unsupported split payment type");
        require(!params.hasKey("extraData") && !params.hasKey("extraScreens"),
                "Split cannot include extraData or extraScreens");
        long amount = BigDecimal.valueOf(params.getDouble("amount")).movePointRight(2).longValueExact();
        require(amount > 0 && amount <= 999999999999L, "Invalid split amount");
        String caller = params.getString("callerId");
        require(caller != null && !caller.trim().isEmpty() && caller.length() <= 36, "Invalid callerId");
        String payload = params.getString("splitPayloadRequest");
        validate(new JSONObject(payload), amount);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("getnet://pagamento/v3/payment"));
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra("paymentType", type);
        intent.putExtra("amount", String.format(Locale.ROOT, "%012d", amount));
        intent.putExtra("callerId", caller);
        intent.putExtra("splitPayloadRequest", payload);
        if (params.hasKey("orderId")) intent.putExtra("orderId", params.getString("orderId"));
        if (params.hasKey("installments")) {
            int count = params.getInt("installments");
            require(count > 0 && (count == 1 || "credit".equals(type)), "Invalid installments");
            intent.putExtra("installments", String.valueOf(count));
            if (count > 1 && params.hasKey("creditType")) {
                intent.putExtra("creditType", params.getString("creditType"));
            }
        }
        if (params.hasKey("allowPrintCurrentTransaction")) {
            intent.putExtra("allowPrintCurrentTransaction",
                    String.valueOf(params.getBoolean("allowPrintCurrentTransaction")));
        }
        return intent;
    }

    private static void require(boolean condition, String error) {
        if (!condition) throw new IllegalArgumentException(error);
    }

    private static String text(JSONObject object, String key, int max) throws Exception {
        Object value = object.get(key);
        require(value instanceof String && !value.toString().trim().isEmpty()
                && value.toString().length() <= max, "Invalid " + key);
        return (String) value;
    }

    private static long cents(JSONObject object, String key, long limit) throws Exception {
        Object value = object.get(key);
        require(value instanceof Integer || value instanceof Long, "Invalid " + key);
        long amount = ((Number) value).longValue();
        require(amount > 0 && amount <= limit, "Invalid " + key);
        return amount;
    }

    static void validate(JSONObject payload, long remaining) throws Exception {
        text(payload, "market_place_id", 36);
        text(payload, "order_id", 36);
        JSONArray sellers = payload.getJSONArray("subsellers_list_payment");
        boolean fixed = false, percentage = false;
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < sellers.length(); i++) {
            JSONObject seller = sellers.getJSONObject(i);
            String id = text(seller, "subseller_id", 9);
            require(id.matches("[0-9]+") && ids.add(id), "Invalid or duplicate subseller");
            long balance = cents(seller, "sale_amount_subseller", remaining);
            remaining -= balance;
            JSONArray items = seller.getJSONArray("items");
            for (int j = 0; j < items.length(); j++) {
                JSONObject item = items.getJSONObject(j);
                text(item, "id", 15);
                text(item, "description", 80);
                long amount = cents(item, "amount", balance);
                balance -= amount;
                if (item.has("transaction_rate_percent")) {
                    percentage = true;
                    require(!fixed, "Mixed commission formats");
                    String rate = text(item, "transaction_rate_percent", 9);
                    require(!item.has("transaction_rate_amount") && rate.matches("[0-9]{9}")
                            && Integer.parseInt(rate) <= 100000000, "Invalid commission");
                } else if (item.has("transaction_rate_amount")) {
                    fixed = true;
                    require(!percentage, "Mixed commission formats");
                    cents(item, "transaction_rate_amount", amount);
                }
            }
            require(balance == 0, "Split item sum mismatch");
        }
        require(remaining == 0, "Split total mismatch");
    }
}
