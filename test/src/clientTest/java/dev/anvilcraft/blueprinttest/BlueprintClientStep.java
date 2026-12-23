package dev.anvilcraft.blueprinttest;

import java.util.function.BooleanSupplier;

record BlueprintClientStep(String name, Runnable action, BooleanSupplier complete) {
}
