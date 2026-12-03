package com.leko.forge.analysis

import ForgeParser
import com.leko.forge.attr.Resolve
import com.leko.forge.attr.SymTab
import com.leko.forge.context.Context
import com.leko.forge.model.CallableSymbol
import com.leko.forge.model.RecordSymbol
import com.leko.forge.model.EnumSymbol
import com.leko.forge.model.span
import com.leko.forge.types.*
import com.leko.forge.util.Log
import org.antlr.v4.runtime.ParserRuleContext

class Check private constructor(context: Context) {
    companion object {
        fun instance(context: Context): Check =
            context.getServices(Check::class) { Check(context) }
    }

    val resolve = Resolve.instance(context)

    val types = Types.instance(context)

    val log = Log.instance(context)

    val symTab = SymTab.instance(context)


    fun checkAssignable(expected: Type, got: Type): Type {
        if (expected == ErrorType || got == ErrorType) return ErrorType
        if (!types.isAssignable(expected, got)) {
            log.diag(typeMismatch(log.lastAnalyzedOrCurrent, expected, got))
            return ErrorType
        }
        return expected
    }

    fun checkSplit(got: Type): Type {
        if (got == ErrorType) return ErrorType
        if (got !is ListType) {
            log.diag(canNotSplit(null, got))
            return ErrorType
        }
        return got
    }

    fun checkAllAssignable(checked: List<Type>, expectedType: Type?): Type {
        if (checked.isEmpty()) {
            if (expectedType != null) return expectedType
            log.diag(listTypeIsAmbiguous(null))
            return ArbitraryType
        }
        var res = checked.first()
        for (curr in checked) {
            if (res == curr) continue
            val sharedSuperType = checkShareCommonSuperType(curr, res, expectedType)
            if (sharedSuperType is ErrorType) {
                if (expectedType != null) {
                    return checkAssignable(expectedType, res)
                }
                return ErrorType
            }
            res = sharedSuperType
        }

        return res
    }

    /**
     * [checkExists] of the type written at [at]. A name that is not found is reported at itself (`Local` in
     * `Map<str, Local>`), other diagnostics at [at].
     */
    fun checkExists(type: Type, at: ParserRuleContext?): Type =
        log.at(at?.span) { exists(type, at as? ForgeParser.TypeContext) }

    fun checkExists(type: Type): Type = exists(type, null)

    /** [checkExists] of [type], which is written as [tree] if that is known. */
    private fun exists(type: Type, tree: ForgeParser.TypeContext?): Type {
        var t = tree
        while (t is ForgeParser.ParenTypeContext) t = t.type()
        return when (type) {
            ArbitraryType -> type
            NothingType -> type
            is TypeVar -> type
            BoolType -> type
            is FunctionType -> {
                val f = t as? ForgeParser.FunctionTypeContext
                FunctionType(
                    type.parameters.mapIndexed { i, p -> exists(p, f?.params?.getOrNull(i)) },
                    exists(type.returnType, f?.ret)
                )
            }
            is ComplexType -> {
                val sym = resolve.resolve(type)
                val named = t as? ForgeParser.NamedTypeContext
                if (sym == null) {
                    log.diag(canNotFindIdentifier(named?.name?.span, displayName(type.name)))
                    ErrorType
                } else {
                    val params = when (sym) {
                        is RecordSymbol -> sym.typeParams
                        is EnumSymbol -> sym.typeParams
                        else -> emptyList()
                    }
                    if (params.size != type.args.size) {
                        log.diag(wrongTypeArguments(named?.span, displayName(type.name), params.size, type.args.size))
                        ErrorType
                    } else {
                        type.copy(args = type.args.mapIndexed { i, a -> exists(a, named?.args?.getOrNull(i)) })
                    }
                }
            }
            LongType -> type
            is TupleType -> TupleType(type.elems.mapIndexed { i, e -> exists(e, (t as? ForgeParser.TupleTypeContext)?.elems?.getOrNull(i)) })
            NullType -> type
            ErrorType -> type
            FloatType -> type
            IntType -> type
            is ListType -> ListType(exists(type.elem, (t as? ForgeParser.ListTypeContext)?.type()))
            is MapType -> (t as? ForgeParser.MapTypeContext).let { m -> MapType(exists(type.key, m?.key), exists(type.value, m?.value)) }
            is SetType -> SetType(exists(type.elem, (t as? ForgeParser.SetTypeContext)?.type()))
            is OptionalType -> OptionalType(exists(type.elem, (t as? ForgeParser.OptionalTypeContext)?.ty))
            is ParserType -> {
                if (resolve.resolve(type) == null) {
                    log.diag(canNotFindParser((t as? ForgeParser.NamedTypeContext)?.name?.span, type.name))
                    ErrorType
                } else {
                    type
                }
            }
            StrType -> type
            PortType, PortRefType, is FlowGraphType -> type
            is TerminalRuleProduction -> TerminalRuleProduction(exists(type.actual, t))
        }
    }

    fun resolveFunction(name: String): CallableSymbol? {
        val sym: CallableSymbol? = (if (resolve.inStd) symTab.stdFunctions[name] else null) ?: symTab.table.values
            .filterIsInstance<CallableSymbol>()
            .find { it.name == name }
            ?: symTab.functions[name]
        if (sym == null) {
            log.diag(functionNotFound(null, name))
        }
        return sym
    }

    /** The type of arithmetic on [t1] and [t2]: int and int is int, with a long a long, with a float a float. */
    fun numericResult(t1: Type, t2: Type): Type? {
        val numeric = setOf(IntType, LongType, FloatType)
        if (t1 !in numeric || t2 !in numeric) return null
        return when {
            t1 == FloatType || t2 == FloatType -> FloatType
            t1 == LongType || t2 == LongType -> LongType
            else -> IntType
        }
    }

    fun checkAdditive(t1: Type, t2: Type): Type {
        if (t1 == ErrorType || t2 == ErrorType) return ErrorType
        numericResult(t1, t2)?.let { return it }
        if (t1 == StrType && t2 == StrType) return StrType
        log.diag(canNotPerformBinaryOperation(null, t1, t2, "+"))
        return ErrorType
    }

    fun checkNegation(type: Type): Type {
        if (type == ErrorType) return ErrorType
        if (type == IntType) return IntType
        if (type == LongType) return LongType
        if (type == FloatType) return FloatType
        log.diag(canNotPerformUnaryOperation(null, type, "negate"))
        return ErrorType
    }

    fun checkInversion(type: Type): Type {
        if (type == ErrorType) return ErrorType
        if (type == IntType) return IntType
        if (type == LongType) return LongType
        if (type == BoolType) return BoolType
        log.diag(canNotPerformUnaryOperation(null, type, "invert"))
        return ErrorType
    }

    fun checkBoolOrInt(type: Type): Type {
        if (type == ErrorType) return ErrorType
        if (type == IntType) return IntType
        if (type == LongType) return LongType
        if (type == BoolType) return BoolType
        log.diag(typeMismatch(null, listOf(IntType, BoolType), type))
        return ErrorType
    }

    fun checkNumericOp(t1: Type, t2: Type, operation: String): Type {
        if (t1 == ErrorType || t2 == ErrorType) return ErrorType
        numericResult(t1, t2)?.let { return it }
        log.diag(canNotPerformBinaryOperation(null, t1, t2, operation))
        return ErrorType
    }

    fun checkConcatOp(t1: Type, t2: Type): Type {
        if (t1 == ErrorType || t2 == ErrorType) return ErrorType
        if (t1 is ListType && t2 is ListType) {
            val sharedSuperType = types.sharedSuperType(t1.elem, t2.elem)
            if (sharedSuperType != null) {
                return ListType(sharedSuperType)
            }
        }
        if (t1 is SetType && t2 is SetType) {
            val sharedSuperType = types.sharedSuperType(t1.elem, t2.elem)
            if (sharedSuperType != null) {
                return SetType(sharedSuperType)
            }
        }
        if (t1 is MapType && t2 is MapType) {
            val sharedSuperKeyType = types.sharedSuperType(t1.key, t2.key)
            val sharedSuperValueType = types.sharedSuperType(t1.value, t2.value)
            if (sharedSuperKeyType != null && sharedSuperValueType != null) {
                return MapType(sharedSuperKeyType, sharedSuperValueType)
            }
        }
        log.diag(canNotPerformBinaryOperation(null, t1, t2, "++"))
        return ErrorType
    }

    fun checkContainerAccess(container: Type, key: Type): Type {
        if (container == ErrorType || key == ErrorType) return ErrorType
        if (container is ListType) {
            checkAssignable(IntType, key)
            return container.elem
        }
        else if (container is MapType) {
            checkAssignable(container.key, key)
            return container.value
        }
        else if (container == StrType) {
            checkAssignable(IntType, key)
            return StrType
        }
        log.diag(typeMismatch(null, listOf(ListType(ArbitraryType), MapType(ArbitraryType, ArbitraryType), StrType), container))
        return ErrorType
    }

    fun checkShareCommonSuperType(t1: Type, t2: Type, expectedType: Type?): Type {
        val sharedSuperTypes = types.sharedSuperType(t1, t2)
        if (sharedSuperTypes == null) {
            if (expectedType != null) {
                checkAssignable(expectedType, t1)
                checkAssignable(expectedType, t2)
                return expectedType
            }
            log.diag(typeMismatch(null, t1, t2))
            return t1
        }
        return sharedSuperTypes
    }

}
