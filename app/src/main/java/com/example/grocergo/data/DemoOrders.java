package com.example.grocergo.data;

import com.example.grocergo.service.ImageCategory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import com.example.grocergo.service.WalletComplaintService;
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

    void add(Order order) {
        orders.add(0,order);
    }

    public void acceptStop(Order order,int stop) {
        order.accept(stop);
        persist.run();
    }

    public boolean dispatchDue(long now) {
        boolean changed=false;
        for(Order order:orders) {
            if(order.stage()!=Stage.PLACED || now<order.dispatchAt || order.isOverdue(now)) continue;
            order.dispatch();
            if(order.stage()==Stage.CANCELLED) order.cancelledAt=now;
            changed=true;
        }
        if(changed) persist.run();
        return changed;
    }

    public long nextDispatchAt() {
        long next=Long.MAX_VALUE;
        long now=System.currentTimeMillis();
        for(Order order:orders) {
            if(order.stage()==Stage.PLACED && !order.isOverdue(now)) next=Math.min(next,order.dispatchAt);
        }
        return next;
    }

    // chỉ cho chủ đơn hủy khi đơn chưa bắt đầu phân sạp
    public boolean cancelOrder(Order order) {
        if(!canCancelOrder(order) || !order.cancel()) return false;
        order.cancelledAt=System.currentTimeMillis();
        persist.run();
        return true;
    }

    public boolean canCancelOrder(Order order) {
        return order.stage()==Stage.PLACED && order.customerPhone.equals(accounts.phone());
    }

    public boolean cancelOverdue(Order order,long now) {
        if(!accounts.isAdmin() || !orders.contains(order) || !order.cancelOverdue(now)) return false;
        order.cancelledAt=now;
        persist.run();
        return true;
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

    public void attachOrderPhoto(Order order,int line,String photo) {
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
        if(isCurrentDriver(order) && order.finishDelivery(System.currentTimeMillis())) persist.run();
    }

    boolean startSampleComplaintWindow(long now) {
        for(Order order:orders) {
            if(order.number!=1000 || !order.isDelivered() || order.deliveredAt>0) continue;
            order.deliveredAt=now;
            return true;
        }
        return false;
    }

    public boolean canSubmitComplaint(Order order,long now) {
        return accounts.isSignedIn() && accounts.role()==DemoAccounts.Role.CUSTOMER
            && orders.contains(order) && order.isDelivered() && order.complaint.isEmpty()
            && (!order.walletCharged || order.customerPhone.equals(accounts.phone()))
            && WalletComplaintService.canSubmitComplaint(order.deliveredAt,now);
    }

    public boolean submitComplaint(Order order,int line,String description,String photo,long now) {
        if(!canSubmitComplaint(order,now) || !isRefundableLine(order,line)
                || description.trim().isEmpty()) return false;
        if(photo!=null && !photo.trim().isEmpty() && order.complaintPhotos().isEmpty()) {
            order.photos.replaceComplaintPhotos(Collections.singletonList(photo.trim()));
        }
        if(!order.hasComplaintPhoto()) return false;
        order.complaint=description.trim();
        order.complaintLine=line;
        order.complainantPhone=accounts.phone();
        persist.run();
        return true;
    }

    public boolean resolveComplaint(Order order,int line,boolean approve) {
        if(!accounts.isAdmin() || !orders.contains(order) || !order.isDelivered() || order.complaint.isEmpty()
                || order.complaintStatus!=ComplaintStatus.PENDING) return false;
        if(approve) {
            if(!isRefundableLine(order,line) || (order.complaintLine>=0 && order.complaintLine!=line)) return false;
            order.refundLine=line;
            order.refundAmount=order.actual(line);
            order.refundAt=System.currentTimeMillis();
        }
        order.complaintStatus=approve?ComplaintStatus.APPROVED:ComplaintStatus.REJECTED;
        persist.run();
        return true;
    }

    private boolean isRefundableLine(Order order,int line) {
        return line>=0 && line<order.lineCount() && !order.isCancelledLine(line) && order.actual(line)>0;
    }

    public static final class Payout {
        private final List<Order> pending=new ArrayList<>();
        private final List<Order> refunds=new ArrayList<>();
        private int gross,fee,refund,paid;

        public int pendingCount() { return pending.size(); }
        public int paidCount() { return paid; }
        public int gross() { return gross; }
        public int fee() { return fee; }
        public int refund() { return refund; }
        public int balance() { return gross-fee-refund; }
        public boolean canPay() { return !pending.isEmpty() && balance()>=0; }
    }

    // giữ khoản khấu trừ trong số dư chờ chi kể cả khi đơn gốc đã được chi trả
    public Map<String,Payout> payouts() {
        Map<String,Payout> summaries=new LinkedHashMap<>();
        for(Order order:orders) if(order.isDelivered()) {
            for(Stop stop:order.stops()) {
                Payout summary=summaries.computeIfAbsent(stop.shop,shop -> new Payout());
                if(order.paidShops.contains(stop.shop)) summary.paid++;
                else {
                    summary.pending.add(order);
                    int goods=0;
                    for(int line:stop.lineIndexes()) goods+=order.actual(line);
                    summary.gross+=goods;
                    summary.fee+=order.commission(goods);
                }
                int refund=order.shopRefund(stop.shop);
                if(refund>0 && !order.refundSettled) {
                    summary.refunds.add(order);
                    summary.refund+=refund;
                }
            }
        }
        return summaries;
    }

    public boolean recordPayout(String shop) {
        if(!accounts.isAdmin()) return false;
        Payout summary=payouts().get(shop);
        if(summary==null || !summary.canPay()) return false;
        for(Order order:summary.pending) order.paidShops.add(shop);
        for(Order order:summary.refunds) order.refundSettled=true;
        persist.run();
        return true;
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
