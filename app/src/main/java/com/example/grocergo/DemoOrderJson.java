package com.example.grocergo;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import static com.example.grocergo.MarketData.*;

final class DemoOrderJson {
    private DemoOrderJson() {}

    static int bounded(int index,int count) { return index>=0 && index<count?index:0; }

    static JSONObject writeAddress(Address a) throws JSONException {
        return new JSONObject().put("name",a.name).put("street",a.street).put("km",a.tenths);
    }
    static Address readAddress(JSONObject a) throws JSONException {
        return new Address(a.getString("name"),a.getString("street"),a.getInt("km"));
    }
    static JSONArray writeLines(List<Line> lines) throws JSONException {
        JSONArray list=new JSONArray();
        for(Line line:lines) list.put(new JSONArray().put(line.productId).put(line.prep).put(line.quantity)
            .put(line.note).put(line.unitPrice));
        return list;
    }
    static List<Line> readLines(JSONArray list) throws JSONException {
        List<Line> result=new ArrayList<>();
        for(int i=0;i<list.length();i++) {
            JSONArray line=list.getJSONArray(i);
            int id=line.getInt(0);
            int price=line.length()>4?line.getInt(4):product(id).price;
            result.add(new Line(id,line.getInt(1),line.getInt(2),line.optString(3,""),price));
        }
        return result;
    }
    static JSONObject writeOrder(Order order) throws JSONException {
        JSONArray weights=new JSONArray(), prices=new JSONArray(), proof=new JSONArray(), stops=new JSONArray(), ratings=new JSONArray();
        JSONArray shops=new JSONArray(), cancelled=new JSONArray(), reviews=new JSONArray(), scalePhotos=new JSONArray();
        for(int weight:order.weights) weights.put(weight);
        for(int price:order.actualPrices) prices.put(price);
        for(boolean item:order.proofs) proof.put(item);
        for(String photo:order.scalePhotos) scalePhotos.put(photo);
        for(int i=0;i<order.lines.size();i++) {
            shops.put(order.assignedShops[i]);
            cancelled.put(order.cancelledLines[i]);
        }
        for(Stop stop:order.stops) {
            stops.put(stop.state.ordinal());
            ratings.put(stop.rating);
            reviews.put(stop.review);
        }
        return new JSONObject().put("number",order.number).put("lines",writeLines(order.lines)).put("address",writeAddress(order.address))
            .put("feePolicy",AdminStore.writeFees(order.fees))
            .put("slot",order.slot).put("stock",order.stock).put("payment",order.payment).put("weights",weights)
            .put("actualPrices",prices)
            .put("assignedShops",shops).put("cancelledLines",cancelled)
            .put("proofs",proof).put("scalePhotos",scalePhotos).put("stops",stops).put("ratings",ratings)
            .put("claimed",order.claimed).put("delivered",order.delivered)
            .put("deliveryPhoto",order.deliveryPhoto).put("complaint",order.complaint)
            .put("dispatchDriver",order.dispatchDriver).put("complaintStatus",order.complaintStatus.ordinal())
            .put("refundLine",order.refundLine).put("refundAmount",order.refundAmount).put("paidShops",new JSONArray(order.paidShops))
            .put("complaintPhoto",order.complaintPhoto)
            .put("driverRating",order.driverRating).put("driverReview",order.driverReview).put("shopReviews",reviews);
    }
    static Order readOrder(JSONObject entry) throws JSONException {
        Order order=new Order(entry.getInt("number"),readLines(entry.getJSONArray("lines")),readAddress(entry.getJSONObject("address")),
            bounded(entry.optInt("slot"),SLOTS.length),bounded(entry.optInt("stock"),STOCK.length),
            bounded(entry.optInt("payment"),PAYMENT.length),AdminStore.readFees(entry.optJSONObject("feePolicy")));
        JSONArray weights=entry.getJSONArray("weights"), proof=entry.getJSONArray("proofs"), stops=entry.getJSONArray("stops"), ratings=entry.getJSONArray("ratings");
        JSONArray prices=entry.optJSONArray("actualPrices");
        JSONArray shops=entry.optJSONArray("assignedShops"), cancelled=entry.optJSONArray("cancelledLines");
        JSONArray reviews=entry.optJSONArray("shopReviews");
        JSONArray scalePhotos=entry.optJSONArray("scalePhotos");
        for(int i=0;i<order.weights.length;i++) {
            order.weights[i]=weights.optInt(i);
            if(prices!=null) order.actualPrices[i]=Math.max(0,prices.optInt(i));
            order.proofs[i]=proof.optBoolean(i);
            if(scalePhotos!=null) order.scalePhotos[i]=scalePhotos.optString(i,"");
            if(shops!=null) order.assignedShops[i]=shops.optString(i,order.assignedShops[i]);
            if(cancelled!=null) order.cancelledLines[i]=cancelled.optBoolean(i);
        }
        order.rebuildStops();
        for(int i=0;i<order.stops.size();i++) {
            order.stops.get(i).state=StopState.values()[bounded(stops.optInt(i),StopState.values().length)];
            order.stops.get(i).rating=ratings.optInt(i);
            if(reviews!=null) order.stops.get(i).review=reviews.optString(i,"");
        }
        order.claimed=entry.optBoolean("claimed");
        order.delivered=entry.optBoolean("delivered");
        order.deliveryPhoto=entry.optString("deliveryPhoto");
        order.complaint=entry.optString("complaint");
        order.dispatchDriver=entry.optString("dispatchDriver");
        order.complaintStatus=ComplaintStatus.values()[bounded(entry.optInt("complaintStatus"),ComplaintStatus.values().length)];
        order.refundLine=entry.optInt("refundLine",-1);
        order.refundAmount=entry.optInt("refundAmount");
        JSONArray paidShops=entry.optJSONArray("paidShops");
        if(paidShops!=null) for(int i=0;i<paidShops.length();i++) order.paidShops.add(paidShops.getString(i));
        order.complaintPhoto=entry.optBoolean("complaintPhoto");
        order.driverRating=entry.optInt("driverRating");
        order.driverReview=entry.optString("driverReview");
        applySavedStockReports(order,entry.optJSONArray("proposedShops"));
        return order;
    }

    private static void applySavedStockReports(Order order,JSONArray proposals) {
        if(proposals==null || order.claimed || order.delivered) return;
        for(int line=0;line<order.lines.size();line++) {
            if(proposals.isNull(line)) continue;
            for(int stop=0;stop<order.stops.size();stop++) {
                if(order.stops.get(stop).lines.contains(line)) {
                    order.reportStock(stop,line);
                    break;
                }
            }
        }
    }
}
