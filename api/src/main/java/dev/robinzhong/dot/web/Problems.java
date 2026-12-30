package dev.robinzhong.dot.web;

import jakarta.validation.ConstraintViolationException;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** The generated interfaces check ranges with bean validation, which on its own would end in a 500. */
@RestControllerAdvice
class Problems {
    @ExceptionHandler
    ProblemDetail outOfRange(ConstraintViolationException e) {
        String detail = e.getConstraintViolations().stream().map(v -> {
            String path = v.getPropertyPath().toString();
            return path.substring(path.lastIndexOf('.') + 1) + " " + v.getMessage();
        }).sorted().collect(Collectors.joining(", "));
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }
}
