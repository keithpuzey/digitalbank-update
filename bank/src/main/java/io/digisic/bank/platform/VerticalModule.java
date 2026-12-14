package io.digisic.bank.platform;

/** A vertical = its definition plus its domain hook. Implementations are Spring beans, picked up automatically. */
public interface VerticalModule extends VerticalHook {
    VerticalDef definition();
}
