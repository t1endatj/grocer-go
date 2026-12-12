package com.example.grocergo.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import static com.example.grocergo.model.MarketData.*;

// xử lý vòng đời đơn mẫu và lưu các thay đổi của đơn
public final class DemoOrders {
    private final List<Order> orders=new ArrayList<>();
    private final List<Order> history=Collections.unmodifiableList(orders);
    private final DemoAccounts accounts;
    private final Runnable persist;

    DemoOrders(DemoAccounts accounts,Runnable persist) {
        this.accounts=accounts;
        this.persist=persist;
    }

    public List<Order> history() { return history; }

    // lọc đơn theo tài khoản khách hiện tại và giữ đơn mẫu dùng chung
    public List<Order> customerHistory() {
        List<Order> result=new ArrayList<>();
        for(Order order:orders) {
            if(!order.walletCharged || order.customerPhone.equals(accounts.phone())) result.add(order);
        }
        return result;
    }

    public int latestNumber() { return orders.get(0).number; }

    public Order find(int number) {
        for(Order order:orders) if(order.number==number) return order;
        return orders.get(0);
    }

    void reset(Address address) {
        orders.clear();
        orders.add(seedOrder(address));
    }

    void add(Order order) {
        orders.add(0,order);
    }

    public void acceptStop(Order order,int stop) {
        order.accept(stop);
        persist.run();
    }

    public void startDispatch(Order order) {
        if(order.stage()!=Stage.PLACED) return;
        order.dispatch();
        persist.run();
    }

    // chỉ cho chủ đơn hủy khi đơn chưa bắt đầu phân sạp
    public boolean cancelOrder(Order order) {
        if(!canCancelOrder(order) || !order.cancel()) return false;
        persist.run();
        return true;
    }

    public boolean canCancelOrder(Order order) {
        return order.stage()==Stage.PLACED && order.customerPhone.equals(accounts.phone());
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

    public void attachOrderPhoto(Order order,int line,String photo) {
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

    // chặn nhận trùng chuyến và chặn tài xế đang có chuyến chưa hoàn tất
    public synchronized boolean claimTrip(Order order) {
        AdminStore.Partner driver=accounts.partner();
        if(driver==null || !driver.driver || driver.status!=AdminStore.PartnerStatus.APPROVED
                || !orders.contains(order) || order.isClaimed() || !order.allReady() || order.isDelivered()
                || hasActiveTrip() || !isAvailableToDriver(order)) return false;
        order.claimed=true;
        order.dispatchDriver=driver.name;
        order.dispatchDriverId=driver.id;
        persist.run();
        return true;
    }

    public boolean hasActiveTrip() {
        return orders.stream().anyMatch(order -> order.isClaimed() && !order.isDelivered()
            && isCurrentDriver(order));
    }

    public boolean isAvailableToDriver(Order order) {
        return (!order.claimed && order.dispatchDriverId.isEmpty() && order.dispatchDriver.isEmpty()) || isCurrentDriver(order);
    }

    public boolean isCurrentDriver(Order order) {
        AdminStore.Partner driver=accounts.partner();
        if(driver==null || !driver.driver) return false;
        return order.dispatchDriverId.isEmpty()?driver.name.equals(order.dispatchDriver):driver.id.equals(order.dispatchDriverId);
    }

    public void pickupStop(Order order,int stop) {
        if(!isCurrentDriver(order)) return;
        order.pickup(stop);
        persist.run();
    }

    public void finishTrip(Order order) {
        if(!isCurrentDriver(order)) return;
        order.finishDelivery();
        persist.run();
    }

    public void submitComplaint(Order order,String description,boolean hasPhoto) {
        order.complaint=description;
        order.complaintPhoto=hasPhoto;
        persist.run();
    }

    // chỉ lưu đánh giá một lần khi đơn đã giao và điểm từng bên hợp lệ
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
        for(Order order:orders) {
            if(!order.delivered || order.driverRating<=0) continue;
            if(!isCurrentDriver(order)) continue;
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
