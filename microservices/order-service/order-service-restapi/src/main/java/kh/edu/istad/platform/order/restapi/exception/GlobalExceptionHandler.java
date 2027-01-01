package kh.edu.istad.platform.order.restapi.exception;

import kh.edu.istad.platform.order.client.DownStreamServiceException;
import kh.edu.istad.platform.order.domain.exception.OrderPriceMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(OrderPriceMismatchException.class)
    public ProblemDetail handlePriceMismatch(OrderPriceMismatchException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(DownStreamServiceException.class)
    public ResponseEntity<?> handle (DownStreamServiceException ex){
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(
                        Map.of(
                                "service", ex.getService(),
                                "message", "Down stream service error",
                                "detail", ex.getMessage()
                        )
                );
    }
}
