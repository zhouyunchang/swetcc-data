package com.swetcc.data.core

import kotlin.reflect.KClass

internal fun KClass<out ResourceKey>.resourceKeyTypeName(): String = simpleName ?: toString()
