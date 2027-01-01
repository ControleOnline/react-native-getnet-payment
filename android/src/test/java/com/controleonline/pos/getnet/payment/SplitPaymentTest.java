package com.controleonline.pos.getnet.payment;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.assertThrows;

public class SplitPaymentTest {
    private JSONObject payload(JSONObject item) throws Exception {
        JSONObject seller = new JSONObject().put("subseller_id", "7000001")
                .put("sale_amount_subseller", 10000).put("items", new JSONArray().put(item));
        return new JSONObject().put("market_place_id", "demo").put("order_id", "TESTE001")
                .put("subsellers_list_payment", new JSONArray().put(seller));
    }

    private JSONObject item() throws Exception {
        return new JSONObject().put("id", "L1").put("description", "Lavagem").put("amount", 10000);
    }

    @Test public void acceptsValidCommissions() throws Exception {
        SplitPayment.validate(payload(item().put("transaction_rate_percent", "010000000")), 10000);
        SplitPayment.validate(payload(item().put("transaction_rate_amount", 1000)), 10000);
    }

    @Test public void rejectsImbalanceAndFractions() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> SplitPayment.validate(payload(item()), 10001));
        assertThrows(IllegalArgumentException.class, () ->
                SplitPayment.validate(payload(item().put("amount", 9999.5)), 10000));
    }

    @Test public void rejectsInvalidCommission() throws Exception {
        assertThrows(IllegalArgumentException.class, () ->
                SplitPayment.validate(payload(item().put("transaction_rate_amount", 10001)), 10000));
        assertThrows(IllegalArgumentException.class, () -> SplitPayment.validate(payload(item()
                .put("transaction_rate_percent", "010000000").put("transaction_rate_amount", 1)), 10000));
    }
}
