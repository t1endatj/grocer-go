package com.example.grocergo.backend;

import static org.junit.Assert.*;

import com.example.grocergo.data.DeliveryWindows;
import com.example.grocergo.data.DemoAccounts;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.model.MarketData.Order;
import com.example.grocergo.service.ImageCategory;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Kiểm thử đồng thời đa luồng với CyclicBarrier(2), mỗi kịch bản lặp 3 lần trực tiếp trên
 * Server.Domain dưới ranh giới giao dịch khóa hàng (tương đương SELECT ... FOR UPDATE của
 * PostgreSQL trong Server.java) cho BUG-07 / TC-28, TC-29, TC-30.
 */
public class ServerConcurrencyTest {
  private static final String ADMIN = "0900000001";
  private static final String SELLER_A = "0900000002"; // S01 - Sạp Rau Cô Lan
  private static final String DRIVER_1 = "0900000007"; // T01
  private static final String DRIVER_2 = "0900000008"; // T02

  private static final List<String> EVIDENCE = Collections.synchronizedList(new ArrayList<>());

  @BeforeClass
  public static void startEvidence() {
    EVIDENCE.clear();
    EVIDENCE.add("=== GrocerGo BUG-07 Concurrency Test Evidence ===");
    EVIDENCE.add("Timestamp UTC: " + Instant.now());
    EVIDENCE.add(
        "Runner: ServerConcurrencyTest (JUnit + CyclicBarrier(2) x3 on Server.Domain transactional lock)");
    EVIDENCE.add("");
  }

  @AfterClass
  public static void saveEvidence() throws Exception {
    Path file = Paths.get("docs", "qa-evidence", "bug07-concurrency-evidence.log");
    Files.createDirectories(file.getParent());
    Files.write(file, EVIDENCE, StandardCharsets.UTF_8);
  }

  /** Mô phỏng ranh giới giao dịch PostgreSQL (SELECT ... FOR UPDATE + rollback + command_receipts). */
  private static final class TransactionalServer {
    private final ReentrantLock dbLock = new ReentrantLock(true);
    private String shared;
    private String admin;
    private final Map<String, String> receipts = new HashMap<>();
    private final Map<String, String> media = new HashMap<>();
    private final AtomicLong clock = new AtomicLong(System.currentTimeMillis());

    TransactionalServer() {
      Server.Prefs p = new Server.Prefs();
      DemoStore seed = new DemoStore(p);
      seed.save();
      seed.admin().save();
      shared = p.getString(Server.STATE, "{}");
      admin = p.getString(Server.ADMIN, "{}");
    }

    String registerCustomer(String phone) {
      dbLock.lock();
      try {
        Server.Domain d = new Server.Domain(shared, admin, "", clock::get, media);
        assertTrue(d.store.accounts().register(phone, "123456", DemoAccounts.Role.CUSTOMER, "KH " + phone, ""));
        d.store.accounts().logout();
        commit(d);
        return phone;
      } finally {
        dbLock.unlock();
      }
    }

    String upload(String phone, ImageCategory cat) {
      String url = Server.BASE + "/v1/media/" + UUID.randomUUID();
      media.put(url, phone + ":" + cat.name());
      return url;
    }

    JSONObject snapshot(String phone) {
      dbLock.lock();
      try {
        return new Server.Domain(shared, admin, phone, clock::get, media).snapshot(null);
      } finally {
        dbLock.unlock();
      }
    }

    void dispatchDueAfter(long deltaMs) {
      dbLock.lock();
      try {
        clock.addAndGet(deltaMs);
        Server.Domain d = new Server.Domain(shared, admin, "", clock::get, media);
        d.store.orders().dispatchDue(clock.get());
        commit(d);
      } finally {
        dbLock.unlock();
      }
    }

    int execute(String phone, String requestId, String op, Object... args) {
      JSONArray a = new JSONArray();
      for (Object arg : args) a.put(JSONObject.wrap(arg));
      JSONObject body = new JSONObject().put("op", op).put("args", a).put("requestId", requestId);
      String key = phone + ":" + requestId;
      String hash = Server.hash(body.toString());

      dbLock.lock(); // tương đương SELECT ... FOR UPDATE trên domain_state & account_state
      try {
        if (receipts.containsKey(key)) {
          return receipts.get(key).equals(hash) ? 200 : 409;
        }
        Server.Domain d = new Server.Domain(shared, admin, phone, clock::get, media);
        Object result = d.command(op, a, body);
        if (Boolean.FALSE.equals(result)) {
          // rollback: không ghi shared/admin
          return 409;
        }
        commit(d);
        receipts.put(key, hash);
        return 200;
      } catch (Server.Failure f) {
        // rollback
        return f.status;
      } catch (Exception e) {
        throw new AssertionError(e);
      } finally {
        dbLock.unlock();
      }
    }

    private void commit(Server.Domain d) {
      d.store.save();
      d.store.admin().save();
      JSONObject s = new JSONObject(d.prefs.getString(Server.STATE, "{}"));
      s.remove("phone");
      shared = s.toString();
      admin = d.prefs.getString(Server.ADMIN, "{}");
    }

    int latestOrderNumber(String phone) {
      JSONArray orders = snapshot(phone).getJSONObject("state").getJSONArray("orders");
      return orders.getJSONObject(0).getInt("number");
    }

    int walletBalance(String phone) {
      return snapshot(phone).getJSONObject("wallet").getInt("balance");
    }

    int walletHeld(String phone) {
      return snapshot(phone).getJSONObject("wallet").getInt("held");
    }

    int prepareReadyOrder(String customer) {
      long tomorrow = DeliveryWindows.day(clock.get(), 1);
      assertEquals(200, execute(customer, UUID.randomUUID().toString(), "add", 1, 500, ""));
      assertEquals(
          200,
          execute(
              customer, UUID.randomUUID().toString(), "chooseDelivery", tomorrow, "08:30 – 10:00"));
      assertEquals(200, execute(customer, UUID.randomUUID().toString(), "placeOrder"));
      int orderNo = latestOrderNumber(customer);
      dispatchDueAfter(20_000L);

      assertEquals(200, execute(SELLER_A, UUID.randomUUID().toString(), "acceptStop", orderNo, 0));
      assertEquals(
          200,
          execute(SELLER_A, UUID.randomUUID().toString(), "fillSampleMeasurements", orderNo, 0));
      String scale = upload(SELLER_A, ImageCategory.SCALE);
      assertEquals(
          200,
          execute(
              SELLER_A,
              UUID.randomUUID().toString(),
              "attachPhotos",
              orderNo,
              "SCALE",
              0,
              new JSONArray(List.of(scale)),
              true));
      assertEquals(200, execute(SELLER_A, UUID.randomUUID().toString(), "prepareStop", orderNo, 0));
      return orderNo;
    }
  }

  // (a) [BUG-07 / TC-28] Hai tài xế claimTrip cùng 1 chuyến qua CyclicBarrier(2), lặp 3 lần
  @Test
  public void bug07_tc28_twoDriversClaimTripConcurrently_3Runs() throws Exception {
    TransactionalServer srv = new TransactionalServer();
    EVIDENCE.add("[BUG-07 / TC-28] Scenario (a): 2 drivers claimTrip same trip x3 (CyclicBarrier=2)");
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      for (int run = 1; run <= 3; run++) {
        String customer = srv.registerCustomer("092800000" + run);
        int orderNo = srv.prepareReadyOrder(customer);
        CyclicBarrier barrier = new CyclicBarrier(2);
        String req1 = UUID.randomUUID().toString();
        String req2 = UUID.randomUUID().toString();

        Future<Integer> f1 =
            pool.submit(
                () -> {
                  barrier.await(5, TimeUnit.SECONDS);
                  return srv.execute(DRIVER_1, req1, "claimTrip", orderNo);
                });
        Future<Integer> f2 =
            pool.submit(
                () -> {
                  barrier.await(5, TimeUnit.SECONDS);
                  return srv.execute(DRIVER_2, req2, "claimTrip", orderNo);
                });
        int s1 = f1.get(10, TimeUnit.SECONDS);
        int s2 = f2.get(10, TimeUnit.SECONDS);
        int[] sorted = new int[] {s1, s2};
        Arrays.sort(sorted);

        String winner = s1 == 200 ? DRIVER_1 : DRIVER_2;
        String winnerReq = s1 == 200 ? req1 : req2;
        // Kiểm tra idempotency khi gọi lại cùng requestId -> 200, gọi lại requestId mới -> 409
        int idempotentRetry = srv.execute(winner, winnerReq, "claimTrip", orderNo);
        int duplicateNewReq =
            srv.execute(winner, UUID.randomUUID().toString(), "claimTrip", orderNo);

        EVIDENCE.add(
            String.format(
                Locale.ROOT,
                "  Run %d: order=#%d driver1(%s)=%d driver2(%s)=%d sorted=%s winner=%s idempotent=%d dupNewReq=%d",
                run,
                orderNo,
                DRIVER_1,
                s1,
                DRIVER_2,
                s2,
                Arrays.toString(sorted),
                winner,
                idempotentRetry,
                duplicateNewReq));
        assertArrayEquals(new int[] {200, 409}, sorted);
        assertEquals(200, idempotentRetry);
        assertEquals(409, duplicateNewReq);

        // Hoàn tất chuyến để tài xế sẵn sàng cho lần chạy tiếp theo
        assertEquals(200, srv.execute(winner, UUID.randomUUID().toString(), "pickupStop", orderNo, 0));
        String handover = srv.upload(winner, ImageCategory.HANDOVER);
        assertEquals(
            200,
            srv.execute(
                winner,
                UUID.randomUUID().toString(),
                "attachPhotos",
                orderNo,
                "HANDOVER",
                -1,
                new JSONArray(List.of(handover)),
                true));
        assertEquals(200, srv.execute(winner, UUID.randomUUID().toString(), "finishTrip", orderNo));
      }
      EVIDENCE.add("  Result: PASS (3/3 runs returned [200, 409])");
      EVIDENCE.add("");
    } finally {
      pool.shutdownNow();
    }
  }

  // (b) [BUG-07 / TC-29] Hai Admin resolveComplaint cùng 1 khiếu nại qua CyclicBarrier(2), lặp 3 lần
  @Test
  public void bug07_tc29_twoAdminsResolveComplaintConcurrently_3Runs() throws Exception {
    TransactionalServer srv = new TransactionalServer();
    EVIDENCE.add(
        "[BUG-07 / TC-29] Scenario (b): 2 admins resolveComplaint same complaint x3 (CyclicBarrier=2)");
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      for (int run = 1; run <= 3; run++) {
        String customer = srv.registerCustomer("092900000" + run);
        int orderNo = srv.prepareReadyOrder(customer);
        assertEquals(200, srv.execute(DRIVER_1, UUID.randomUUID().toString(), "claimTrip", orderNo));
        assertEquals(200, srv.execute(DRIVER_1, UUID.randomUUID().toString(), "pickupStop", orderNo, 0));
        String handover = srv.upload(DRIVER_1, ImageCategory.HANDOVER);
        assertEquals(
            200,
            srv.execute(
                DRIVER_1,
                UUID.randomUUID().toString(),
                "attachPhotos",
                orderNo,
                "HANDOVER",
                -1,
                new JSONArray(List.of(handover)),
                true));
        assertEquals(200, srv.execute(DRIVER_1, UUID.randomUUID().toString(), "finishTrip", orderNo));

        int balBefore = srv.walletBalance(customer);
        String compPhoto = srv.upload(customer, ImageCategory.COMPLAINT);
        assertEquals(
            200,
            srv.execute(
                customer,
                UUID.randomUUID().toString(),
                "attachPhotos",
                orderNo,
                "COMPLAINT",
                -1,
                new JSONArray(List.of(compPhoto)),
                true));
        assertEquals(
            200,
            srv.execute(
                customer, UUID.randomUUID().toString(), "submitComplaint", orderNo, 0, "Dập nát #" + run));

        CyclicBarrier barrier = new CyclicBarrier(2);
        Future<Integer> f1 =
            pool.submit(
                () -> {
                  barrier.await(5, TimeUnit.SECONDS);
                  return srv.execute(ADMIN, UUID.randomUUID().toString(), "resolveComplaint", orderNo, 0, true);
                });
        Future<Integer> f2 =
            pool.submit(
                () -> {
                  barrier.await(5, TimeUnit.SECONDS);
                  return srv.execute(ADMIN, UUID.randomUUID().toString(), "resolveComplaint", orderNo, 0, true);
                });
        int s1 = f1.get(10, TimeUnit.SECONDS);
        int s2 = f2.get(10, TimeUnit.SECONDS);
        int[] sorted = new int[] {s1, s2};
        Arrays.sort(sorted);

        int balAfter = srv.walletBalance(customer);
        JSONObject ordJson = srv.snapshot(customer).getJSONObject("state").getJSONArray("orders").getJSONObject(0);
        int refund = ordJson.getInt("refundAmount");

        EVIDENCE.add(
            String.format(
                Locale.ROOT,
                "  Run %d: order=#%d admin1=%d admin2=%d sorted=%s walletBefore=%d refund=%d walletAfter=%d",
                run,
                orderNo,
                s1,
                s2,
                Arrays.toString(sorted),
                balBefore,
                refund,
                balAfter));
        assertArrayEquals(new int[] {200, 409}, sorted);
        assertTrue(refund > 0);
        assertEquals(balBefore + refund, balAfter);
      }
      EVIDENCE.add("  Result: PASS (3/3 runs refunded exactly once, [200, 409])");
      EVIDENCE.add("");
    } finally {
      pool.shutdownNow();
    }
  }

  // (c) [BUG-07 / TC-30] 1 khách có số dư chỉ đủ 1 đơn gửi 2 placeOrder độc lập cùng lúc, lặp 3 lần
  @Test
  public void bug07_tc30_oneCustomerTwoIndependentPlaceOrdersConcurrently_3Runs() throws Exception {
    TransactionalServer srv = new TransactionalServer();
    EVIDENCE.add(
        "[BUG-07 / TC-30] Scenario (c): 1 customer 2 independent placeOrder (balance for 1 only) x3 (CyclicBarrier=2)");
    ExecutorService pool = Executors.newFixedThreadPool(2);
    long tomorrow = DeliveryWindows.day(System.currentTimeMillis(), 1);
    try {
      for (int run = 1; run <= 3; run++) {
        String customer = srv.registerCustomer("093000000" + run);
        int balBefore = srv.walletBalance(customer); // 500.000đ mặc định
        assertEquals(500_000, balBefore);

        // Mỗi yêu cầu độc lập tự thêm 2,5 kg Cá chẽm tươi (~345.000đ -> hold ~412k > 250k) và đặt đơn
        Callable<Integer> placeBatch =
            () -> {
              JSONArray batch =
                  new JSONArray()
                      .put(new JSONObject().put("op", "add").put("args", new JSONArray(List.of(4, 2500, ""))))
                      .put(
                          new JSONObject()
                              .put("op", "chooseDelivery")
                              .put("args", new JSONArray(List.of(tomorrow, "08:30 – 10:00"))))
                      .put(new JSONObject().put("op", "placeOrder").put("args", new JSONArray()));
              return srv.execute(customer, UUID.randomUUID().toString(), "batch", batch);
            };

        CyclicBarrier barrier = new CyclicBarrier(2);
        Future<Integer> f1 =
            pool.submit(
                () -> {
                  barrier.await(5, TimeUnit.SECONDS);
                  return placeBatch.call();
                });
        Future<Integer> f2 =
            pool.submit(
                () -> {
                  barrier.await(5, TimeUnit.SECONDS);
                  return placeBatch.call();
                });
        int s1 = f1.get(10, TimeUnit.SECONDS);
        int s2 = f2.get(10, TimeUnit.SECONDS);
        int[] sorted = new int[] {s1, s2};
        Arrays.sort(sorted);

        int balAfter = srv.walletBalance(customer);
        int heldAfter = srv.walletHeld(customer);
        int orderCount = srv.snapshot(customer).getJSONObject("state").getJSONArray("orders").length();

        EVIDENCE.add(
            String.format(
                Locale.ROOT,
                "  Run %d: customer=%s req1=%d req2=%d sorted=%s ordersCreated=%d walletBefore=%d walletAfter=%d held=%d",
                run,
                customer,
                s1,
                s2,
                Arrays.toString(sorted),
                orderCount,
                balBefore,
                balAfter,
                heldAfter));
        assertArrayEquals(new int[] {200, 409}, sorted);
        assertEquals(1, orderCount);
        assertTrue("Số dư không được âm", balAfter >= 0);
        assertEquals(balBefore - heldAfter, balAfter);
      }
      EVIDENCE.add("  Result: PASS (3/3 runs created exactly 1 order, [200, 409], wallet never negative)");
    } finally {
      pool.shutdownNow();
    }
  }
}
