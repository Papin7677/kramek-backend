package cz.kramek.checkout.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import cz.kramek.catalog.OutOfStockException;

@RestControllerAdvice
class CheckoutErrors {
    @ExceptionHandler(OutOfStockException.class)
    ProblemDetail outOfStock(OutOfStockException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Some items are no longer in stock");
        p.setProperty("skuIds", e.skuIds());   // the frontend can mark exactly those lines
        return p;
    }
}
