package vn.rikkei.cinemabox.booking;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/**
 * Xử lý đặt vé và huỷ vé an toàn đồng thời.
 * Khoá theo từng showtimeId ở tầng ứng dụng kết hợp PESSIMISTIC_WRITE và TransactionTemplate
 * để giữ dữ liệu nhất quán, tránh hết connection/lock timeout khi nhiều request cùng lúc.
 */
@Service
public class BookingService {

    private static final String STATUS_CONFIRMED = "CONFIRMED";
    private static final String STATUS_CANCELLED = "CANCELLED";
    private static final String LEVEL_GOLD = "GOLD";

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final PaymentGateway paymentGateway;
    private final TransactionTemplate transactionTemplate;
    private final ConcurrentHashMap<Long, ReentrantLock> showtimeLocks = new ConcurrentHashMap<>();

    public BookingService(
            BookingRepository bookingRepository,
            CustomerRepository customerRepository,
            ShowtimeRepository showtimeRepository,
            PaymentGateway paymentGateway,
            PlatformTransactionManager transactionManager) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.paymentGateway = paymentGateway;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public BookingResponse create(CreateBookingRequest req) {
        ReentrantLock lock = lockForShowtime(req.showtimeId());
        lock.lock();
        try {
            return transactionTemplate.execute(status -> doCreate(req));
        } finally {
            lock.unlock();
        }
    }

    public BookingResponse cancel(Long bookingId) {
        Long showtimeId = bookingRepository.findShowtimeIdById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + bookingId));
        ReentrantLock lock = lockForShowtime(showtimeId);
        lock.lock();
        try {
            return transactionTemplate.execute(status -> doCancel(bookingId));
        } finally {
            lock.unlock();
        }
    }

    private ReentrantLock lockForShowtime(Long showtimeId) {
        return showtimeLocks.computeIfAbsent(showtimeId, id -> new ReentrantLock(true));
    }

    private BookingResponse doCreate(CreateBookingRequest req) {
        Customer customer = customerRepository.findById(req.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId()));
        Showtime showtime = showtimeRepository.findByIdForUpdate(req.showtimeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId()));

        if (showtime.getAvailableSeats() < req.quantity()) {
            throw new NotEnoughSeatsException("Suất chiếu không đủ ghế trống");
        }

        long rawAmount = showtime.getPrice() * req.quantity();
        long totalAmount = LEVEL_GOLD.equals(customer.getMemberLevel())
                ? (rawAmount * 80) / 100
                : rawAmount;

        showtime.setAvailableSeats(showtime.getAvailableSeats() - req.quantity());
        showtimeRepository.saveAndFlush(showtime);

        String paymentRef = paymentGateway.charge(customer.getId(), totalAmount);

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(req.quantity());
        booking.setTotalAmount(totalAmount);
        booking.setStatus(STATUS_CONFIRMED);
        booking.setPaymentRef(paymentRef);

        Booking saved = bookingRepository.saveAndFlush(booking);
        return BookingResponse.from(saved);
    }

    private BookingResponse doCancel(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + bookingId));
        if (!STATUS_CONFIRMED.equals(booking.getStatus())) {
            throw new InvalidStateException("Chỉ có thể huỷ vé đang ở trạng thái CONFIRMED");
        }
        Showtime showtime = showtimeRepository.findByIdForUpdate(booking.getShowtime().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy suất chiếu id=" + booking.getShowtime().getId()));

        showtime.setAvailableSeats(showtime.getAvailableSeats() + booking.getQuantity());
        booking.setStatus(STATUS_CANCELLED);

        showtimeRepository.saveAndFlush(showtime);
        Booking saved = bookingRepository.saveAndFlush(booking);
        return BookingResponse.from(saved);
    }
}
