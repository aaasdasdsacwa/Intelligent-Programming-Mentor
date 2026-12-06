package com.tutor.smart.sandbox.model;

import java.util.List;

/** 先编译一次，编译成功后按输入顺序返回每次独立运行的结果。 */
public record ExecuteCodeBatchResponse(ExecuteCodeResponse compileError, List<ExecuteCodeResponse> results) {
}
