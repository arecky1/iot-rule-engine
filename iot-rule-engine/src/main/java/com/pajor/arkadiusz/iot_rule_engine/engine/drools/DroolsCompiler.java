package com.pajor.arkadiusz.iot_rule_engine.engine.drools;

/** How Drools compiles the generated DRL. Both produce the same rule network semantics. */
public enum DroolsCompiler {

    /** Classic DRL compilation with constraints evaluated through MVEL (drools-mvel). */
    MVEL,

    /**
     * Executable model (drools-model-compiler): DRL is translated to Java code and compiled,
     * so constraints run as plain Java lambdas. The compilation mode recommended since Drools 8;
     * slower to build, faster to evaluate.
     */
    EXECUTABLE_MODEL
}
