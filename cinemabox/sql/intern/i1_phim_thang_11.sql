-- I1. Phim khởi chiếu trong tháng 11/2026 (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT m.title, s.start_time, m.RELEASE_DATE
FROM MOVIES m
JOIN showtimes s ON s.movie_id = m.id
WHERE s.start_time >= '2026-11-01' AND s.start_time <= '2026-11-30'
ORDER BY m.RELEASE_DATE ASC, m.TITLE ASC;