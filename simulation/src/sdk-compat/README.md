# SDK compatibility layer

Small stand-ins for FTC SDK classes that virtual_robot does not provide, so real robot code compiles
in the simulator **without edits**. Each file copies the real SDK's public API (names and types) and
explains in its Javadoc what does or doesn't work in simulation.

Rules:
- Only add what real TeamCode actually uses. A failing `:Simulation:compileJava` shows what's missing.
- Never change virtual_robot itself (third_party/). Add the class here instead.
- If a class can't be faithfully stood in, exclude the robot file in the season's `lab-config.gradle`
  with a reason.
