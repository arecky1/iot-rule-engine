package com.pajor.arkadiusz.iot_rule_engine.service;

import com.pajor.arkadiusz.iot_rule_engine.dto.RuleCreateRequest;
import com.pajor.arkadiusz.iot_rule_engine.dto.RuleUpdateRequest;
import com.pajor.arkadiusz.iot_rule_engine.engine.condition.ConditionParser;
import com.pajor.arkadiusz.iot_rule_engine.engine.RuleCache;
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
    private final RuleCache ruleCache;

    public RuleService(RuleRepository ruleRepository, ConditionParser conditionParser, RuleCache ruleCache) {
        this.ruleRepository = ruleRepository;
        this.conditionParser = conditionParser;
        this.ruleCache = ruleCache;
    }

    public List<Rule> getRules(){
        return ruleRepository.findAll();
    }

    public Rule getRuleById(Long id){
        return ruleRepository.findById(id).orElseThrow(() -> new RuleNotFoundException(id));
    }

    public Rule createRule (RuleCreateRequest request){
        validateCondition(request.getConditionJson());

        Rule rule = Rule.builder()
                .name(request.getName())
                .conditionJson(request.getConditionJson())
                .action(request.getAction())
                .active(true)
                .build();

        Rule savedRule = ruleRepository.save(rule);
        ruleCache.reload();
        return savedRule;
    }

    public Rule updateRule(RuleUpdateRequest request, Long id){
        Rule rule = ruleRepository.findById(id).orElseThrow(() -> new RuleNotFoundException(id));

        if(!rule.isActive()){
            throw new InactiveRuleException(id);
        }

        if(request.getName() != null) rule.setName(request.getName());
        if(request.getConditionJson() != null){
            validateCondition(request.getConditionJson());
            rule.setConditionJson(request.getConditionJson());
        }
        if(request.getAction() != null) rule.setAction(request.getAction());

        Rule savedRule = ruleRepository.save(rule);
        ruleCache.reload();
        return savedRule;
    }

    public Rule deleteRuleById(Long id){
        Rule ruleToDelete = ruleRepository.findById(id).orElseThrow(() -> new RuleNotFoundException(id));
        ruleToDelete.setActive(false);
        ruleRepository.save(ruleToDelete);
        ruleCache.reload();
        return ruleToDelete;
    }

    public Rule activateRuleById(Long id){
        Rule ruleToActivate = ruleRepository.findById(id).orElseThrow(() -> new RuleNotFoundException(id));

        if(!ruleToActivate.isActive()){
            ruleToActivate.setActive(true);
        }

        Rule savedRule = ruleRepository.save(ruleToActivate);
        ruleCache.reload();
        return savedRule;
    }

    private void validateCondition(String json){
        try{
            conditionParser.parse(json);
        }catch (Exception e){
            throw new InvalidConditionException("Invalid rule condition " + e.getMessage());
        }
    }
}
