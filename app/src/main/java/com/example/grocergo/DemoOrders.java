package com.example.grocergo;

import com.example.grocergo.service.ImageCategory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.function.BiFunction;
import org.json.JSONArray;
import org.json.JSONException;
import static com.example.grocergo.MarketData.*;

// xử lý vòng đời đơn mẫu và lưu các thay đổi của đơn
public final class DemoOrders {
    private final List<Order> orders=new ArrayList<>();
    private final List<Order> history=Collections.unmodifiableList(orders);
    private final DemoAccounts accounts;
    private final Supplier<String> defaultDriverName;
    private final BiFunction<Order,Integer,String> alternateShop;
    private final Runnable persist;

    DemoOrders(DemoAccounts accounts,Supplier<String> defaultDriverName,BiFunction<Order,Integer,String> alternateShop,Runnable persist) {
        this.accounts=accounts;
        this.defaultDriverName=defaultDriverName;
        this.alternateShop=alternateShop;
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

    int latestNumber() { return orders.get(0).number; }

    Order find(int number) {
        Order exact=findExact(number);
        return exact!=null?exact:orders.get(0);
    }

    public Order findExact(int number) {
        for(Order order:orders) if(order.number==number) return order;
        return null;
    }

    public Set<String> referencedPhotoPaths() {
        Set<String> refs=new LinkedHashSet<>();
        for(Order order:orders) refs.addAll(order.photos.allPhotoPaths());
        return refs;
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

    public void startDispatch(Order order) {
        if(order.stage()!=Stage.PLACED) return;
        order.dispatchStarted=true;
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

    public List<String> reportOutOfStock(Order order,int stop,int line) {
        List<String> clearedPhotos=order.reportStock(stop,line,alternateShop.apply(order,line));
        persist.run();
        return clearedPhotos;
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

    /**
     * Gắn danh sách đường dẫn ảnh đã lưu vào đúng nhóm ảnh của đơn và trả về các đường dẫn cũ bị thay thế.
     */
    public List<String> attachPhotos(Order order,ImageCategory category,int lineIndex,List<String> paths,boolean replaceExisting) {
        if(order==null || category==null || paths==null || paths.isEmpty()) return Collections.emptyList();
        List<String> replaced;
        switch(category) {
            case SCALE:
                replaced=replaceExisting
                    ? order.photos.replaceScalePhotos(lineIndex,paths)
                    : addAndReturnEmpty(order.photos.addScalePhotos(lineIndex,paths));
                break;
            case HANDOVER:
                replaced=replaceExisting
                    ? order.photos.replaceHandoverPhotos(paths)
                    : addAndReturnEmpty(order.photos.addHandoverPhotos(paths));
                break;
            case COMPLAINT:
                replaced=replaceExisting
                    ? order.photos.replaceComplaintPhotos(paths)
                    : addAndReturnEmpty(order.photos.addComplaintPhotos(paths));
                break;
            default:
                return Collections.emptyList();
        }
        persist.run();
        return replaced;
    }

    private static List<String> addAndReturnEmpty(List<String> ignoredAdded) {
        return Collections.emptyList();
    }

    void attachOrderPhoto(Order order,int line,String photo) {
        if(photo==null || photo.isEmpty()) return;
        if(line<0) attachPhotos(order,ImageCategory.HANDOVER,-1,Collections.singletonList(photo),true);
        else attachPhotos(order,ImageCategory.SCALE,line,Collections.singletonList(photo),true);
    }

    public boolean prepareStop(Order order,int stop) {
        if(!order.markReady(stop)) return false;
        persist.run();
        return true;
    }

    // chặn nhận trùng chuyến và chặn tài xế đang có chuyến chưa hoàn tất
    public boolean claimTrip(Order order) {
        String driver=driverName();
        if(order.isClaimed() || !order.allReady() || order.isDelivered() || hasActiveTrip()
                || (!order.driverName().isEmpty() && !order.driverName().equals(driver))) return false;
        order.claimed=true;
        order.dispatchDriver=driver;
        persist.run();
        return true;
    }

    public boolean hasActiveTrip() {
        String driver=driverName();
        return orders.stream().anyMatch(order -> order.isClaimed() && !order.isDelivered()
            && driver.equals(order.driverName()));
    }

    private String driverName() {
        String name=accounts.role()==DemoAccounts.Role.DRIVER?accounts.partnerName():"";
        return name.isEmpty()?defaultDriverName.get():name;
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
        if(order.photos.complaintPhotos().isEmpty()) {
            order.photos.setLegacyComplaintFlag(hasPhoto);
        }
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
        String name=driverName();
        for(Order order:orders) {
            if(!order.delivered || order.driverRating<=0) continue;
            if(!name.equals(order.dispatchDriver)) continue;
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
