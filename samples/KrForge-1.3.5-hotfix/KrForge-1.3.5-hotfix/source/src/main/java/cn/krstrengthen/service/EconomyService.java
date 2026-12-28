package cn.krstrengthen.service;
/** Vault is optional and resolved only when installed. */
public final class EconomyService {
 private final Object economy;
 public EconomyService(Object e){economy=e;}
 public boolean isAvailable(){return economy!=null;}
 public Object economy(){return economy;}
}
