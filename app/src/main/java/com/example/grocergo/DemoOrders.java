package com.example.grocergo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONException;
import static com.example.grocergo.MarketData.*;

public final class DemoOrders {
    private final List<Order> orders=new ArrayList<>();
    private final List<Order> history=Collections.unmodifiableList(orders);
    private final DemoAccounts accounts;
    private final Supplier<String> defaultDriverName;
    private final Runnable persist;

    DemoOrders(DemoAccounts accounts,Supplier<String> defaultDriverName,Runnable persist) {
        this.accounts=accounts;
        this.defaultDriverName=defaultDriverName;
        this.persist=persist;
    }

    public List<Order> history() { return history; }

    int latestNumber() { return orders.get(0).number; }

    Order find(int number) {
        for(Order order:orders) if(order.number==number) return order;
        return orders.get(0);
    }

    void reset(Address address) {
        orders.clear();
        orders.add(seedOrder(address));
    }

    Order create(List<Line> lines,Address address,int slot,int stock,int payment,FeePolicy fees) {
        Order order=new Order(latestNumber()+1,lines,address,slot,stock,payment,fees);
        orders.add(0,order);
        return order;
    }

    public void acceptStop(Order order,int stop) {
        order.accept(stop);
        persist.run();
    }

    public void reportOutOfStock(Order order,int stop,int line) {
        order.reportStock(stop,line);
        persist.run();
    }

    public void fillSampleMeasurements(Order order,int stop) {
        order.fillSampleMeasurements(stop);
        persist.run();
    }

    public void updateWeight(Order order,int stop,int line,int grams) {
        order.weigh(stop,line,grams);
        persist.run();
    }

    public void updateActualPrice(Order order,int stop,int line,int amount) {
        order.setActualPrice(stop,line,amount);
        persist.run();
    }

    void attachOrderPhoto(Order order,int line,String photo) {
        if(line<0) order.deliveryPhoto=photo;
        else {
            order.scalePhotos[line]=photo;
            order.proofs[line]=!photo.isEmpty();
        }
        persist.run();
    }

    public boolean prepareStop(Order order,int stop) {
        if(!order.markReady(stop)) return false;
        persist.run();
        return true;
    }

    public boolean claimTrip(Order order) {
        if(order.isClaimed() || !order.allReady() || order.isDelivered()) return false;
        order.claimed=true;
        if(order.driverName().isEmpty()) {
            String name=accounts.role()==DemoAccounts.Role.DRIVER?accounts.partnerName():"";
            order.dispatchDriver=name.isEmpty()?defaultDriverName.get():name;
        }
        persist.run();
        return true;
    }

    public void pickupStop(Order order,int stop) {
        order.pickup(stop);
        persist.run();
    }

    public void finishTrip(Order order) {
        order.finishDelivery();
        persist.run();
    }

    public void submitComplaint(Order order,String description,boolean hasPhoto) {
        order.complaint=description;
        order.complaintPhoto=hasPhoto;
        persist.run();
    }

    public boolean submitReview(Order order,int[] scores,String[] comments) {
        if(!order.delivered || order.isReviewed() || scores.length!=order.stops.size()+1
                || comments.length!=scores.length) return false;
        for(int score:scores) if(score<1 || score>5) return false;
        order.driverRating=scores[0];
        order.driverReview=comments[0];
        for(int i=0;i<order.stops.size();i++) {
            Stop stop=order.stops.get(i);
            stop.rating=scores[i+1];
            stop.review=comments[i+1];
        }
        persist.run();
        return true;
    }

    public double sellerRating(String shop) {
        int stars=20, count=5;
        for(Order order:orders) {
            if(!order.delivered) continue;
            for(Stop stop:order.stops) {
                if(stop.rating<=0 || !stop.shop.equals(shop)) continue;
                stars+=stop.rating;
                count++;
            }
        }
        return (double) stars/count;
    }

    public double driverRating() {
        int stars=0, count=0;
        String name=accounts.role()==DemoAccounts.Role.DRIVER?accounts.partnerName():defaultDriverName.get();
        for(Order order:orders) {
            if(!order.delivered || order.driverRating<=0) continue;
            if(!order.dispatchDriver.isEmpty() && !order.dispatchDriver.equals(name)) continue;
            stars+=order.driverRating;
            count++;
        }
        return count==0?0:(double) stars/count;
    }

    JSONArray writeState() throws JSONException {
        JSONArray state=new JSONArray();
        for(Order order:orders) state.put(DemoOrderJson.writeOrder(order));
        return state;
    }

    void restoreState(JSONArray state) throws JSONException {
        List<Order> restored=new ArrayList<>();
        for(int i=0;i<state.length();i++) restored.add(DemoOrderJson.readOrder(state.getJSONObject(i)));
        if(restored.isEmpty()) return;
        orders.clear();
        orders.addAll(restored);
    }
}
