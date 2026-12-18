package org.firstinspires.ftc.robotcore.external.function;

/** Partytime lab: the FTC SDK's ContinuationResult (the code a Continuation runs). */
public interface ContinuationResult<T> {
    void handle(T t);
}
