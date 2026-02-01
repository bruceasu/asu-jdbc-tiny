package me.asu;

public record ActionResult(
        boolean success,
        Object data,
        Throwable cause) {
}