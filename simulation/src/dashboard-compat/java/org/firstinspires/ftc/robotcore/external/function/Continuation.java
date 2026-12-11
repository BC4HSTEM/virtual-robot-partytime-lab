package org.firstinspires.ftc.robotcore.external.function;

/** Partytime lab: minimal version of the FTC SDK's Continuation (runs the consumer right away). */
public class Continuation<T> {
    private final T target;

    private Continuation(T target) { this.target = target; }

    public static <T> Continuation<T> createTrivial(T target) { return new Continuation<>(target); }

    public T getTarget() { return target; }
}
