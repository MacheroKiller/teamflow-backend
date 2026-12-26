package com.amuryllis.teamflow_backend.error;

import com.amuryllis.teamflow_backend.account.EmailOffException;
import com.amuryllis.teamflow_backend.account.InvalidCodeException;
import com.amuryllis.teamflow_backend.ratelimit.TooManyRequestsException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.convert.ConversionFailedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.databind.exc.MismatchedInputException;

/** Turns every failure into an ApiError. What it does not expect is logged, never told. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
  private static final String INVALID = "Some values are not valid";

  @ExceptionHandler(NotFoundException.class)
  public ResponseEntity<Object> notFound(NotFoundException ex) {
    return answer(HttpStatus.NOT_FOUND, ex.getMessage(), List.of());
  }

  @ExceptionHandler(InvalidRequestException.class)
  public ResponseEntity<Object> invalid(InvalidRequestException ex) {
    return answer(
        HttpStatus.BAD_REQUEST,
        INVALID,
        List.of(new ApiError.Field(ex.field(), ex.getMessage())));
  }

  /** With the field too, for who reads the errors by field. */
  @ExceptionHandler(InvalidCodeException.class)
  public ResponseEntity<Object> invalidCode(InvalidCodeException ex) {
    return answer(
        HttpStatus.BAD_REQUEST,
        ex.getMessage(),
        List.of(new ApiError.Field("code", "is not valid or has expired")));
  }

  @ExceptionHandler(EmailOffException.class)
  public ResponseEntity<Object> emailOff(EmailOffException ex) {
    return answer(HttpStatus.CONFLICT, ex.getMessage(), List.of());
  }

  @ExceptionHandler(ConflictException.class)
  public ResponseEntity<Object> conflict(ConflictException ex) {
    return answer(HttpStatus.CONFLICT, ex.getMessage(), List.of());
  }

  @ExceptionHandler(ForbiddenException.class)
  public ResponseEntity<Object> forbidden(ForbiddenException ex) {
    return answer(HttpStatus.FORBIDDEN, ex.getMessage(), List.of());
  }

  @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
  public ResponseEntity<Object> changedMeanwhile(ObjectOptimisticLockingFailureException ex) {
    return answer(
        HttpStatus.CONFLICT,
        "Somebody else changed it first. Read it again before saving.",
        List.of());
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<Object> rejectedByTheDatabase(DataIntegrityViolationException ex) {
    log.warn("The database rejected a change", ex);
    return answer(
        HttpStatus.CONFLICT, "The change does not fit the data that is already saved", List.of());
  }

  @ExceptionHandler(BadCredentialsException.class)
  public ResponseEntity<Object> wrongLogin(BadCredentialsException ex) {
    return answer(HttpStatus.UNAUTHORIZED, "Wrong username or password", List.of());
  }

  @ExceptionHandler(TooManyRequestsException.class)
  public ResponseEntity<Object> tooMany(TooManyRequestsException ex) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.retryAfterSeconds()))
        .contentType(MediaType.APPLICATION_JSON)
        .body(ApiError.of(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage()));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Object> unexpected(Exception ex) {
    log.error("Unexpected failure", ex);
    HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
    return answer(status, describe(status), List.of());
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    return answer(
        HttpStatus.BAD_REQUEST,
        INVALID,
        ex.getFieldErrors().stream()
            .map(
                error ->
                    new ApiError.Field(
                        error.getField(),
                        error.isBindingFailure() ? expected(typeOf(error)) : message(error)))
            .toList());
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    if (ex.getCause() instanceof MismatchedInputException cause && !cause.getPath().isEmpty()) {
      String field =
          cause.getPath().stream()
              .map(step -> step.getPropertyName())
              .filter(name -> name != null)
              .collect(Collectors.joining("."));
      return answer(
          HttpStatus.BAD_REQUEST,
          INVALID,
          List.of(new ApiError.Field(field, expected(cause.getTargetType()))));
    }
    return answer(HttpStatus.BAD_REQUEST, "The body must be valid JSON", List.of());
  }

  @Override
  protected ResponseEntity<Object> handleMissingServletRequestParameter(
      MissingServletRequestParameterException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    return answer(
        HttpStatus.BAD_REQUEST,
        INVALID,
        List.of(new ApiError.Field(ex.getParameterName(), "is required")));
  }

  @Override
  protected ResponseEntity<Object> handleTypeMismatch(
      TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    String name =
        ex instanceof MethodArgumentTypeMismatchException argument
            ? argument.getName()
            : ex.getPropertyName();
    return answer(
        HttpStatus.BAD_REQUEST,
        INVALID,
        List.of(new ApiError.Field(name, expected(ex.getRequiredType()))));
  }

  /** The rest of what Spring rejects: only its status is told, never its own words. */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex, Object body, HttpHeaders headers, HttpStatusCode code, WebRequest request) {
    HttpStatus status = HttpStatus.valueOf(code.value());
    if (status.is5xxServerError()) {
      log.error("Unexpected failure", ex);
    }
    return ResponseEntity.status(status)
        .headers(headers)
        .contentType(MediaType.APPLICATION_JSON)
        .body(ApiError.of(status, describe(status)));
  }

  static String describe(HttpStatus status) {
    return switch (status) {
      case BAD_REQUEST -> "The request is not valid";
      case UNAUTHORIZED -> "The token is missing, wrong, expired or revoked";
      case FORBIDDEN -> "Not allowed";
      case NOT_FOUND -> "There is nothing at this address";
      case METHOD_NOT_ALLOWED -> "This address does not accept that method";
      case UNSUPPORTED_MEDIA_TYPE -> "Send the body as application/json";
      case NOT_ACCEPTABLE -> "The API only answers application/json";
      default ->
          status.is5xxServerError()
              ? "Something failed on our side. Try again later."
              : "The request cannot be accepted";
    };
  }

  private static ResponseEntity<Object> answer(
      HttpStatus status, String message, List<ApiError.Field> fields) {
    return ResponseEntity.status(status)
        .contentType(MediaType.APPLICATION_JSON)
        .body(ApiError.of(status, message, fields));
  }

  /** What the value had to be. Inside a list, what each of its values had to be. */
  private static Class<?> typeOf(FieldError error) {
    if (!error.contains(TypeMismatchException.class)) {
      return null;
    }
    TypeMismatchException mismatch = error.unwrap(TypeMismatchException.class);
    return mismatch.getCause() instanceof ConversionFailedException conversion
        ? conversion.getTargetType().getType()
        : mismatch.getRequiredType();
  }

  private static String message(MessageSourceResolvable error) {
    return error.getDefaultMessage() == null ? "is not valid" : error.getDefaultMessage();
  }

  private static String expected(Class<?> type) {
    if (type != null && type.isEnum()) {
      return "must be one of "
          + Arrays.stream(type.getEnumConstants())
              .map(String::valueOf)
              .collect(Collectors.joining(", "));
    }
    boolean isNumber =
        type != null
            && (Number.class.isAssignableFrom(type) || type == int.class || type == long.class);
    return isNumber ? "must be a number" : "is not valid";
  }
}
