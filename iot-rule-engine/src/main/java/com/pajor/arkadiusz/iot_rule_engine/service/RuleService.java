package com.pajor.arkadiusz.iot_rule_engine.service;

import com.pajor.arkadiusz.iot_rule_engine.dto.RuleUpdateRequest;
import com.pajor.arkadiusz.iot_rule_engine.engine.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.exception.InactiveRuleException;
import com.pajor.arkadiusz.iot_rule_engine.exception.InvalidConditionException;
import com.pajor.arkadiusz.iot_rule_engine.exception.RuleNotFoundException;
import com.pajor.arkadiusz.iot_rule_engine.model.Rule;
import com.pajor.arkadiusz.iot_rule_engine.repository.RuleRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RuleService {

    private final RuleRepository ruleRepository;
    private final ConditionParser conditionParser;

    public RuleService(RuleRepository ruleRepository, ConditionParser conditionParser) {
        this.ruleRepository = ruleRepository;
        this.conditionParser = conditionParser;
    }

    public List<Rule> getRules(){
        return ruleRepository.findAll();
    }

    public Rule getRuleById(Long id){
        return ruleRepository.findById(id).orElseThrow(() -> new RuleNotFoundException(id));
    }

    public Rule createRule (Rule rule){
        validateCondition(rule.getConditionJson());
        return ruleRepository.save(rule);
    }

    public Rule updateRule(RuleUpdateRequest updatedRule, Long id){
        Rule rule = ruleRepository.findById(id).orElseThrow(() -> new RuleNotFoundException(id));

        if(!rule.isActive()){
            throw new InactiveRuleException(id);
        }

        if(updatedRule.getName() != null) rule.setName(updatedRule.getName());
        if(updatedRule.getConditionJson() != null){
            validateCondition(updatedRule.getConditionJson());
            rule.setConditionJson(updatedRule.getConditionJson());
        }
        if(updatedRule.getAction() != null) rule.setAction(updatedRule.getAction());

        return ruleRepository.save(rule);
    }

    public Rule deleteRuleById(Long id){
        Rule ruleToDelete = ruleRepository.findById(id).orElseThrow(() -> new RuleNotFoundException(id));
        ruleToDelete.setActive(false);
        ruleRepository.save(ruleToDelete);
        return ruleToDelete;
    }

    public Rule activateRuleById(Long id){
        Rule ruleToActivate = ruleRepository.findById(id).orElseThrow(() -> new RuleNotFoundException(id));

        if(!ruleToActivate.isActive()){
            ruleToActivate.setActive(true);
        }

        return ruleRepository.save(ruleToActivate);
    }

    private void validateCondition(String json){
        try{
            conditionParser.parse(json);
        }catch (Exception e){
            throw new InvalidConditionException("Invalid rule condition " + e.getMessage());
        }
    }
}
