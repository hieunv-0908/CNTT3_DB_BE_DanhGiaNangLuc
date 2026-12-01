package vn.rikkei.cinemabox.common;

/** Ném ra khi trùng dữ liệu duy nhất. GlobalExceptionHandler chuyển thành 409 CONFLICT. */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
