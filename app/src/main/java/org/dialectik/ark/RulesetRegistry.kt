package org.dialectik.ark

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

sealed interface RulesetRegistrationResult {
 data class Registered(val ruleset:IntegrityRegisteredRuleset):RulesetRegistrationResult
 data class Rejected(val reason:String):RulesetRegistrationResult
}

class IntegrityRegisteredRuleset private constructor(
 val packageId:String,
 val packageVersion:String,
 val payloadSha256:String,
 rules:List<SemanticEvidenceRule>
) {
 private val registeredRules=rules.toList()
 val rules:List<SemanticEvidenceRule> get()=registeredRules.toList()

 companion object {
  fun register(verified:VerifiedRulesetPayload):RulesetRegistrationResult {
   val parsed=StrictRulesetParser.parse(verified.payloadBytes)
   if(parsed is ParsedRuleset.Rejected) return RulesetRegistrationResult.Rejected(parsed.reason)
   val rules=(parsed as ParsedRuleset.Success).rules
   return RulesetRegistrationResult.Registered(
    IntegrityRegisteredRuleset(verified.packageId,verified.packageVersion,verified.payloadSha256,rules)
   )
  }
 }
}

/**
 * Integrity-bound deterministic registration only. It does not establish
 * PackageLifecycle trust/availability and is not semantic-assessment authority.
 */
object RulesetRegistry {
 fun register(verified:VerifiedRulesetPayload):RulesetRegistrationResult =
  IntegrityRegisteredRuleset.register(verified)
}

private sealed interface ParsedRuleset {
 data class Success(val rules:List<SemanticEvidenceRule>):ParsedRuleset
 data class Rejected(val reason:String):ParsedRuleset
}

private object StrictRulesetParser {
 fun parse(bytes:ByteArray):ParsedRuleset {
  val text=try {
   StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
  } catch(_:Exception) { return ParsedRuleset.Rejected("RULESET payload is not strict UTF-8.") }
  return try {
   val root=StrictJson(text).parseObject()
   if(root.keys!=setOf("schemaVersion","rules")) reject("RULESET root fields are invalid.")
   if(root["schemaVersion"]!=1L) reject("Unsupported RULESET schema version.")
   val rawRules=root["rules"] as? List<*> ?: reject("RULESET rules must be an array.")
   val seen=mutableSetOf<String>()
   val rules=rawRules.map { raw ->
    val obj=raw as? Map<*,*> ?: reject("RULESET rule must be an object.")
    if(obj.keys!=setOf("ruleId","propositionId","evidenceId","source","support")) reject("RULESET rule fields are invalid.")
    val ruleId=obj.string("ruleId")
    if(!seen.add(ruleId)) reject("Duplicate RULESET ruleId.")
    val source=obj["source"] as? Map<*,*> ?: reject("RULESET source must be an object.")
    if(source.keys!=setOf("packageId","documentId","revision","spanId")) reject("RULESET source fields are invalid.")
    val span=source["spanId"]
    if(span!=null && span !is String) reject("RULESET spanId must be string or null.")
    val support=try { EvidenceSupport.valueOf(obj.string("support")) }
     catch(_:IllegalArgumentException) { reject("Invalid RULESET support value.") }
    SemanticEvidenceRule(ruleId,obj.string("propositionId"),obj.string("evidenceId"),
     SourceRef(source.string("packageId"),source.string("documentId"),source.string("revision"),span as String?),support)
   }
   ParsedRuleset.Success(rules)
  } catch(e:RulesetParseException) { ParsedRuleset.Rejected(e.message ?: "Invalid RULESET payload.") }
 }
 private fun Map<*,*>.string(name:String):String {
  val value=this[name] as? String ?: reject("RULESET $name must be a string.")
  if(value.isBlank()) reject("RULESET $name must not be blank.")
  return value
 }
 private fun reject(reason:String):Nothing=throw RulesetParseException(reason)
}

private class RulesetParseException(message:String):RuntimeException(message)

private class StrictJson(private val input:String) {
 // The deepest schema-v1 container is root → rules → rule → source.
 private val maxContainerDepth=4
 private var p=0
 fun parseObject():Map<String,Any?> {
  val value=parseValue(0); ws()
  if(p!=input.length) fail("Trailing RULESET data.")
  @Suppress("UNCHECKED_CAST")
  return value as? Map<String,Any?> ?: fail("RULESET root must be an object.")
 }
 private fun parseValue(containerDepth:Int):Any? {
  ws(); if(p>=input.length) fail("Unexpected end of RULESET.")
  val token=input[p]
  if((token=='{' || token=='[') && containerDepth>=maxContainerDepth) fail("RULESET JSON nesting limit exceeded.")
  return when(token) {
   '{'->objectValue(containerDepth+1); '['->arrayValue(containerDepth+1); '"'->stringValue()
   'n'->{literal("null");null}; 't'->{literal("true");true}; 'f'->{literal("false");false}
   '-',in '0'..'9'->numberValue(); else->fail("Invalid RULESET JSON token.")
  }
 }
 private fun objectValue(containerDepth:Int):Map<String,Any?> {
  expect('{'); ws(); val out=linkedMapOf<String,Any?>()
  if(take('}')) return out
  while(true) {
   ws(); if(p>=input.length || input[p]!='"') fail("Object key must be a string.")
   val key=stringValue(); if(out.containsKey(key)) fail("Duplicate JSON object key.")
   ws(); expect(':'); out[key]=parseValue(containerDepth); ws()
   if(take('}')) return out
   expect(',')
  }
 }
 private fun arrayValue(containerDepth:Int):List<Any?> {
  expect('['); ws(); val out=mutableListOf<Any?>()
  if(take(']')) return out
  while(true) { out+=parseValue(containerDepth); ws(); if(take(']')) return out; expect(',') }
 }
 private fun stringValue():String {
  expect('"'); val out=StringBuilder()
  while(p<input.length) {
   val c=input[p++]
   when {
    c=='"'->return out.toString()
    c=='\\'->{
     if(p>=input.length) fail("Truncated JSON escape.")
     when(val e=input[p++]) {
      '"','\\','/'->out.append(e); 'b'->out.append('\b'); 'f'->out.append('\u000c')
      'n'->out.append('\n'); 'r'->out.append('\r'); 't'->out.append('\t'); 'u'->appendUnicodeEscape(out)
      else->fail("Invalid JSON escape.")
     }
    }
    c.code<0x20->fail("Unescaped JSON control character.")
    c.isHighSurrogate()->{ if(p>=input.length || !input[p].isLowSurrogate()) fail("Unpaired high surrogate."); out.append(c);out.append(input[p++]) }
    c.isLowSurrogate()->fail("Unpaired low surrogate.")
    else->out.append(c)
   }
  }
  fail("Unterminated JSON string.")
 }
 private fun appendUnicodeEscape(out:StringBuilder) {
  val c=hex4().toChar()
  if(c.isHighSurrogate()) {
   if(p+1>=input.length || input[p]!='\\' || input[p+1]!='u') fail("Unpaired escaped high surrogate.")
   p+=2; val low=hex4().toChar(); if(!low.isLowSurrogate()) fail("Invalid escaped surrogate pair.")
   out.append(c);out.append(low)
  } else { if(c.isLowSurrogate()) fail("Unpaired escaped low surrogate."); out.append(c) }
 }
 private fun hex4():Int {
  if(p+4>input.length) fail("Truncated Unicode escape.")
  var value=0
  repeat(4) {
   val digit=when(val c=input[p++]) {
    in '0'..'9' -> c-'0'
    in 'A'..'F' -> c-'A'+10
    in 'a'..'f' -> c-'a'+10
    else -> fail("Invalid Unicode escape.")
   }
   value=(value shl 4) or digit
  }
  return value
 }
 private fun numberValue():Long {
  val start=p; take('-'); if(p>=input.length) fail("Invalid number.")
  if(input[p]=='0') p++ else { if(input[p] !in '1'..'9') fail("Invalid number."); while(p<input.length&&input[p].isDigit())p++ }
  if(p<input.length&&(input[p]=='.'||input[p]=='e'||input[p]=='E')) fail("RULESET numbers must be integers.")
  return input.substring(start,p).toLongOrNull()?:fail("Invalid integer.")
 }
 private fun literal(s:String){if(!input.startsWith(s,p))fail("Invalid JSON literal.");p+=s.length}
 private fun ws(){while(p<input.length&&input[p] in charArrayOf(' ','\t','\r','\n'))p++}
 private fun expect(c:Char){ws();if(p>=input.length||input[p]!=c)fail("Expected '$c'.");p++}
 private fun take(c:Char):Boolean{ws();if(p<input.length&&input[p]==c){p++;return true};return false}
 private fun fail(message:String):Nothing=throw RulesetParseException(message)
}
