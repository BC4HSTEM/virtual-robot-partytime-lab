package org.firstinspires.ftc.robotcore.external.function;

/**
 * Partytime lab: minimal version of the FTC SDK's Continuation. There are no handler threads on the desktop, so
 * {@link #dispatch} runs the code right away, on the caller's thread.
 */
public class Continuation<T> {
    private final T target;

    private Continuation(T target) { this.target = target; }

    public static <T> Continuation<T> createTrivial(T target) { return new Continuation<>(target); }

    public T getTarget() { return target; }

    /** Runs {@code action} with the target, as {@code continuation.dispatch(consumer -> consumer.accept(frame))} expects. */
    public void dispatch(ContinuationResult<? super T> action) { action.handle(target); }
}
