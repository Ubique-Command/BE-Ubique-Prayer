package com.ubique.prayer.prayer;

import jakarta.validation.ConstraintViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

@RestControllerAdvice(assignableTypes = PrayerController.class)
class PrayerErrorHandler {
    record Error(String code,String message) {}
    record Failure(Error error) {}
    @ExceptionHandler(PrayerException.class)
    ResponseEntity<Failure> handle(PrayerException e) { return failure(e.status,e.code,e.getMessage()); }
    @ExceptionHandler({MethodArgumentNotValidException.class,HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,ConstraintViolationException.class,HandlerMethodValidationException.class})
    ResponseEntity<Failure> invalid(Exception e) { return failure(HttpStatus.BAD_REQUEST,"INVALID_REQUEST","입력값을 확인해주세요."); }
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ResponseEntity<Failure> conflict(Exception e) { return failure(HttpStatus.CONFLICT,"STALE_PRAYER","변경된 기도제목을 다시 불러와주세요."); }
    private ResponseEntity<Failure> failure(HttpStatus status,String code,String message) {
        return ResponseEntity.status(status).body(new Failure(new Error(code,message)));
    }
}
