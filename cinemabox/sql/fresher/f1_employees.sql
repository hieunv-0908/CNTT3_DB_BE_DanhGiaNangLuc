-- F1. Lệnh CREATE TABLE employees (xem đề). Chỉ tạo bảng employees, không sửa bảng có sẵn.
CREATE table employees (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    role ENUM('CASHIER', 'MANAGER', 'TECHNICIAN') NOT NULL,
    room_id BIGINT,
    salary BIGINT NOT NULL CHECK (salary >= 4000000),
    hired_at DATE NOT NULL DEFAULT CURRENT_DATE,
    FOREIGN KEY (room_id) REFERENCES rooms(id)
);
