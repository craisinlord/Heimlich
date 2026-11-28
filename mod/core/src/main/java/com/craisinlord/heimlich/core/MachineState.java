package com.craisinlord.heimlich.core;

public record MachineState(long heapAfterGc, long heapMax, long ramFree, long ramTotal, double systemCpu, double processCpu, int processors) {
}
