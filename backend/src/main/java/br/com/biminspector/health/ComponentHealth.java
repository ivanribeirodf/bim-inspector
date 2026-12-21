package br.com.biminspector.health;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ComponentHealth(Status status, String details) {

    public enum Status { UP, DOWN }

    public static ComponentHealth up() {
        return new ComponentHealth(Status.UP, null);
    }

    public static ComponentHealth down(String details) {
        return new ComponentHealth(Status.DOWN, details);
    }

    @JsonIgnore
    public boolean isUp() {
        return status == Status.UP;
    }
}
