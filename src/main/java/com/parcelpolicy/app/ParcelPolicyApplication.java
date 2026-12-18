package com.parcelpolicy.app;

import com.parcelpolicy.config.EngineConfig;
import com.parcelpolicy.errors.DiagnosticLogger;
import com.parcelpolicy.errors.ErrorCode;

/**
 * CLI entrypoint for the ParcelPolicy Return Approval Engine.
 *
 * <p>Currently guards startup with {@link AuthoritativePipelinePlaceholder} until
 * {@code SPEC-01} through {@code SPEC-10} are supplied.
 */
public final class ParcelPolicyApplication {

    private static final int EXIT_FAILURE = 1;

    private ParcelPolicyApplication() {
    }

    public static void main(String[] args) {
        int exitCode = run(args, new DiagnosticLogger(System.err));
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    static int run(String[] args, DiagnosticLogger logger) {
        EngineConfig config = EngineConfig.defaults();
        try {
            // Will wire BoundedLineReader -> LineProcessor -> ProcessingEngine once SPEC-01..10 resolve.
            if (args != null && args.length > 0 && "--check-config".equals(args[0])) {
                return config.resourceLimits().maxLineLengthBytes() > 0 ? 0 : EXIT_FAILURE;
            }
            AuthoritativePipelinePlaceholder.unimplementedEvaluator();
            return 0;
        } catch (UnsupportedOperationException ex) {
            logger.errorFatal(ErrorCode.IO_FAILURE, ex.getMessage());
            return EXIT_FAILURE;
        }
    }
}
