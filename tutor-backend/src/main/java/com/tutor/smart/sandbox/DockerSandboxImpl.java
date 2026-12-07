package com.tutor.smart.sandbox;

import cn.hutool.core.io.FileUtil;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.InspectExecResponse;
import com.github.dockerjava.api.model.AccessMode;
import com.github.dockerjava.api.model.Bind;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.Volume;
import com.github.dockerjava.core.command.ExecStartResultCallback;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.sandbox.model.ExecuteCodeBatchResponse;
import com.tutor.smart.sandbox.model.ExecuteCodeRequest;
import com.tutor.smart.sandbox.model.ExecuteCodeResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
@RequiredArgsConstructor
public class DockerSandboxImpl implements CodeSandbox {

    private static final long DEFAULT_TIME_LIMIT_MS = 5000;
    private static final long COMPILE_LIMIT_MS = 30_000;
    private static final long COMPILE_MEMORY_MB = 512;
    private static final long DEFAULT_MEMORY_MB = 128;
    private static final long MIN_MEMORY_MB = 64;
    private static final int OUTPUT_LIMIT_BYTES = 64 * 1024;
    private static final int ERROR_LIMIT_CHARS = 8192;

    private final DockerClient dockerClient;

    @Override
    public ExecuteCodeResponse executeCode(ExecuteCodeRequest request) {
        ExecuteCodeBatchResponse batch = executeCases(request, Collections.singletonList(request.getInputCase()));
        return batch.compileError() == null ? batch.results().get(0) : batch.compileError();
    }

    @Override
    public ExecuteCodeBatchResponse executeCases(ExecuteCodeRequest request, List<String> inputs) {
        if (StringUtils.isBlank(request.getCode()) || inputs.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "代码和测试用例不能为空");
        }
        Language language = languageFor(request.getLanguage());
        long timeLimit = request.getTimeLimitMs() != null && request.getTimeLimitMs() > 0
                ? request.getTimeLimitMs() : DEFAULT_TIME_LIMIT_MS;
        long memoryMb = request.getMemoryLimitMb() != null && request.getMemoryLimitMb() > 0
                ? Math.max(request.getMemoryLimitMb(), MIN_MEMORY_MB) : DEFAULT_MEMORY_MB;

        Path workspace = null;
        try {
            workspace = Files.createTempDirectory(Files.createDirectories(Path.of("temp").toAbsolutePath()), "judge-");
            Files.writeString(workspace.resolve("Main" + language.suffix()), request.getCode());
            ProcessResult compile = execute(workspace, language, language.compileCommand(),
                    COMPILE_MEMORY_MB, AccessMode.rw, COMPILE_LIMIT_MS);
            if (compile.timedOut() || compile.exitCode() != 0) {
                String message = compile.timedOut() ? "编译超时，编译时限 " + COMPILE_LIMIT_MS + " ms"
                        : failureMessage("编译失败", compile);
                return new ExecuteCodeBatchResponse(ExecuteCodeResponse.builder().status(2).errorMsg(message).build(),
                        List.of());
            }

            List<ExecuteCodeResponse> results = new ArrayList<>(inputs.size());
            for (String input : inputs) {
                Files.writeString(workspace.resolve("input.txt"), StringUtils.defaultString(input));
                ProcessResult run = execute(workspace, language, language.runCommand(),
                        memoryMb, AccessMode.ro, timeLimit);
                results.add(runtimeResponse(run, timeLimit));
            }
            return new ExecuteCodeBatchResponse(null, results);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("判题执行被中断", e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "判题执行中断，请重试");
        } catch (IOException | RuntimeException e) {
            log.error("Docker 判题服务异常", e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "判题服务暂不可用，请稍后重试");
        } finally {
            if (workspace != null) {
                try {
                    FileUtil.del(workspace.toFile());
                } catch (RuntimeException e) {
                    log.warn("清理判题工作目录失败: {}", workspace, e);
                }
            }
        }
    }

    private ProcessResult execute(Path workspace, Language language, String command, long memoryMb,
                                  AccessMode mountMode, long timeoutMs) throws IOException, InterruptedException {
        HostConfig hostConfig = HostConfig.newHostConfig()
                .withMemory(memoryMb * 1024 * 1024)
                .withNanoCPUs(1_000_000_000L)
                .withNetworkMode("none")
                .withBinds(new Bind(dockerPath(workspace), new Volume("/app"), mountMode));
        String containerId = dockerClient.createContainerCmd(language.image())
                .withHostConfig(hostConfig)
                .withCmd("sleep", "3600")
                .exec().getId();
        try {
            dockerClient.startContainerCmd(containerId).exec();
            String execId = dockerClient.execCreateCmd(containerId)
                    .withCmd("sh", "-c", command)
                    .withAttachStdout(true)
                    .withAttachStderr(true)
                    .exec().getId();

            LimitedOutput stdout = new LimitedOutput();
            LimitedOutput stderr = new LimitedOutput();
            try (ExecStartResultCallback callback = new ExecStartResultCallback(stdout, stderr)) {
                long start = System.nanoTime();
                dockerClient.execStartCmd(execId).exec(callback);
                boolean finished = callback.awaitCompletion(timeoutMs, TimeUnit.MILLISECONDS);
                long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                if (!finished) {
                    // 先结束容器，解除仍在读取的 Docker 输出流。
                    dockerClient.killContainerCmd(containerId).exec();
                    return new ProcessResult(true, -1, null, null, false, elapsedMs);
                }

                InspectExecResponse exec = dockerClient.inspectExecCmd(execId).exec();
                Long exitCode = exec.getExitCodeLong();
                if (exitCode == null || Boolean.TRUE.equals(exec.isRunning())) {
                    throw new IOException("Docker 未返回有效的进程退出状态");
                }
                return new ProcessResult(false, exitCode, stdout.text(), stderr.text(), stdout.truncated, elapsedMs);
            }
        } finally {
            try {
                dockerClient.removeContainerCmd(containerId).withForce(true).exec();
            } catch (RuntimeException e) {
                log.warn("清理判题容器失败: {}", containerId, e);
            }
        }
    }

    private static ExecuteCodeResponse runtimeResponse(ProcessResult run, long timeLimit) {
        ExecuteCodeResponse.ExecuteCodeResponseBuilder response = ExecuteCodeResponse.builder().runTime(run.elapsedMs());
        if (run.timedOut()) {
            return response.status(4).errorMsg("运行超时，本测试点时限 " + timeLimit + " ms").build();
        }
        if (run.exitCode() != 0) {
            return response.status(3).errorMsg(failureMessage("运行失败", run)).build();
        }
        if (run.truncated()) {
            return response.status(3).errorMsg("标准输出超过 " + OUTPUT_LIMIT_BYTES + " 字节").build();
        }
        return response.status(0).output(run.stdout().trim()).build();
    }

    private static String failureMessage(String label, ProcessResult process) {
        String diagnostics = StringUtils.firstNonBlank(process.stderr(), process.stdout());
        String message = label + "（退出码 " + process.exitCode() + "）";
        return diagnostics == null ? message : StringUtils.abbreviate(message + "\n" + diagnostics, ERROR_LIMIT_CHARS);
    }

    private static String dockerPath(Path path) {
        String value = path.toString().replace('\\', '/');
        if (value.length() > 2 && value.charAt(1) == ':') {
            return "/" + Character.toLowerCase(value.charAt(0)) + value.substring(2);
        }
        return value;
    }

    private static Language languageFor(String language) {
        return switch (StringUtils.defaultIfBlank(language, "java").toLowerCase(Locale.ROOT)) {
            case "python" -> new Language(".py", "python:3.10-alpine",
                    "exec python3 -m py_compile /app/Main.py", "exec python3 /app/Main.py < /app/input.txt");
            case "cpp" -> new Language(".cpp", "frolvlad/alpine-gxx",
                    "exec g++ -O3 /app/Main.cpp -o /app/program", "exec /app/program < /app/input.txt");
            case "go" -> new Language(".go", "golang:1.20-alpine",
                    "CGO_ENABLED=0 GOMAXPROCS=2 exec go build -p 2 -o /app/program /app/Main.go",
                    "exec /app/program < /app/input.txt");
            case "javascript" -> new Language(".js", "node:18-alpine",
                    "exec node --check /app/Main.js", "exec node /app/Main.js < /app/input.txt");
            case "java" -> new Language(".java", "eclipse-temurin:17-jdk-alpine",
                    "exec javac -encoding UTF-8 /app/Main.java", "exec java -cp /app Main < /app/input.txt");
            default -> throw new BusinessException(ErrorCode.PARAMS_ERROR, "不支持的编程语言");
        };
    }

    private record Language(String suffix, String image, String compileCommand, String runCommand) {
    }

    private record ProcessResult(boolean timedOut, long exitCode, String stdout, String stderr,
                                 boolean truncated, long elapsedMs) {
    }

    private static class LimitedOutput extends OutputStream {
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        private boolean truncated;

        @Override
        public void write(int value) {
            if (buffer.size() < OUTPUT_LIMIT_BYTES) {
                buffer.write(value);
            } else {
                truncated = true;
            }
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            int kept = Math.min(length, OUTPUT_LIMIT_BYTES - buffer.size());
            buffer.write(bytes, offset, kept);
            truncated |= kept < length;
        }

        private String text() {
            return buffer.toString(StandardCharsets.UTF_8);
        }
    }
}
