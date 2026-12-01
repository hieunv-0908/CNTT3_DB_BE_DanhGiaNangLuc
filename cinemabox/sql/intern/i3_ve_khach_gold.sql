-- I3. Vé đã xác nhận của khách GOLD (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT b.id AS booking_id,c.FULL_NAME, m.title, s.start_time, b.total_amount
FROM CUSTOMERS c
JOIN BOOKINGS b ON b.customer_id = c.id
JOIN showtimes s ON b.showtime_id = s.id
JOIN movies m ON s.movie_id = m.id
WHERE b.status = 'CONFIRMED' AND c.MEMBER_LEVEL = 'GOLD'
ORDER BY b.TOTAL_AMOUNT DESC, b.ID ASC;