-- F3. Khách mua nhiều vé (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT c.full_name,
c.email,
COUNT(b.id) AS tong_ve
FROM customers c
JOIN bookings b ON b.customer_id = c.id AND b.status = 'CONFIRMED'
GROUP BY c.id, c.full_name, c.email
HAVING COUNT(b.ID) >= 6
ORDER BY tong_ve DESC, c.email ASC;