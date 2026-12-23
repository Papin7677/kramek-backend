package cz.kramek.admin.internal;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import cz.kramek.order.CannotFulfilException;

/** Two admins clicking at once is a conflict to explain, not a server error. */
@RestControllerAdvice(basePackageClasses = AdminErrors.class)
class AdminErrors {
    @ExceptionHandler({OptimisticLockingFailureException.class, IllegalStateException.class})
    ProblemDetail changedMeanwhile() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The order changed in the meantime. Reload and try again.");
    }

    @ExceptionHandler(CannotFulfilException.class)
    ProblemDetail cannotFulfil() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The goods are no longer in stock. Return the payment to the customer.");
    }
}
