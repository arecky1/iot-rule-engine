package com.pajor.arkadiusz.iot_rule_engine.controller;

import com.pajor.arkadiusz.iot_rule_engine.dto.RuleUpdateRequest;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.service.RuleService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/rules")
public class RuleController {

    private final RuleService ruleService;

    public RuleController(RuleService ruleService) {
        this.ruleService = ruleService;
    }

    @GetMapping
    public List<Rule> getAllRules(){
        return ruleService.getRules();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Rule> getRuleById(@PathVariable Long id){
        return ResponseEntity.ok(ruleService.getRuleById(id));
    }

    @PostMapping
    public ResponseEntity<Rule> createRule(@RequestBody Rule rule){
        Rule saved = ruleService.createRule(rule);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/update/{id}")
    public ResponseEntity<Rule> updateRule(@RequestBody RuleUpdateRequest updated, @PathVariable Long id){
        return ResponseEntity.ok(ruleService.updateRule(updated, id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Rule> deleteRule(@PathVariable Long id){
        return ResponseEntity.ok(ruleService.deleteRuleById(id));
    }

    @PutMapping("/activate/{id}")
    public ResponseEntity<Rule> activateRule(@PathVariable Long id){
        return ResponseEntity.ok(ruleService.activateRuleById(id));
    }
}
