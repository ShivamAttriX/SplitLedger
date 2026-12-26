package com.splitledger.app;
import java.math.*;
/** Decimal-only calculator with normal multiplication/division precedence. */
final class AmountCalculator {
    private String expression;private int position;
    static String evaluate(String value){if(value==null||value.length()>120)throw new IllegalArgumentException("Enter a shorter calculation.");AmountCalculator p=new AmountCalculator();p.expression=value.replace(" ","").replace('×','*').replace('÷','/').replace('−','-');BigDecimal result=p.sum();if(p.position!=p.expression.length())throw new IllegalArgumentException("Check your calculation.");if(result.signum()<=0)throw new IllegalArgumentException("Amount must be greater than zero.");try{String rounded=result.setScale(2,RoundingMode.HALF_UP).toPlainString();LedgerMath.amount(rounded);return rounded;}catch(ArithmeticException e){throw new IllegalArgumentException("Amount is too large.");}}
    private BigDecimal sum(){BigDecimal r=product();while(position<expression.length()){char op=expression.charAt(position);if(op!='+'&&op!='-')break;position++;BigDecimal right=product();r=op=='+'?r.add(right):r.subtract(right);}return r;}
    private BigDecimal product(){BigDecimal r=number();while(position<expression.length()){char op=expression.charAt(position);if(op!='*'&&op!='/')break;position++;BigDecimal right=number();if(op=='/'&&right.signum()==0)throw new IllegalArgumentException("Cannot divide by zero.");r=op=='*'?r.multiply(right):r.divide(right,12,RoundingMode.HALF_UP);}return r;}
    private BigDecimal number(){int start=position;if(position<expression.length()&&(expression.charAt(position)=='-'||expression.charAt(position)=='+'))position++;while(position<expression.length()&&(Character.isDigit(expression.charAt(position))||expression.charAt(position)=='.'))position++;try{return new BigDecimal(expression.substring(start,position));}catch(NumberFormatException e){throw new IllegalArgumentException("Enter numbers between operators.");}}
}
