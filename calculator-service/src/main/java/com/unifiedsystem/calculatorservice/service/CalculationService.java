package com.unifiedsystem.calculatorservice.service;

import org.springframework.stereotype.Service;

@Service
public class CalculationService {

    public double sum(double a, double b) {
        return a + b;
    }

    public double sub(double a, double b) {
        return a - b;
    }

    public double mul(double a, double b) {
        return a * b;
    }

    public double div(double a, double b) {
        if (b == 0) {
            throw new IllegalArgumentException("Divisão por zero.");
        }
        return a / b;
    }
}
