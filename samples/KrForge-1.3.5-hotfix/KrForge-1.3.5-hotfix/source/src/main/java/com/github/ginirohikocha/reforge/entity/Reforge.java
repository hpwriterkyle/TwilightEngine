package com.github.ginirohikocha.reforge.entity;

import java.util.List;
import java.util.Map;

public class Reforge {
    private String id;
    private List<String> random;
    private List<String> randomOne;
    private List<String> unlockOne;
    private Map<String, List<String>> fixedOne;
    private Map<String, String> fixed;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public List<String> getRandom() {
        return random;
    }

    public void setRandom(List<String> random) {
        this.random = random;
    }

    public List<String> getRandomOne() {
        return randomOne;
    }

    public void setRandomOne(List<String> randomOne) {
        this.randomOne = randomOne;
    }

    public List<String> getUnlockOne() {
        return unlockOne;
    }

    public void setUnlockOne(List<String> unlockOne) {
        this.unlockOne = unlockOne;
    }

    public Map<String, List<String>> getFixedOne() {
        return fixedOne;
    }

    public void setFixedOne(Map<String, List<String>> fixedOne) {
        this.fixedOne = fixedOne;
    }

    public Map<String, String> getFixed() {
        return fixed;
    }

    public void setFixed(Map<String, String> fixed) {
        this.fixed = fixed;
    }
}
