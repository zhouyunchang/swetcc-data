package com.swetcc.data.core

import java.lang.reflect.Member
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoreApiGuardTest {
    @Test
    fun resourceKeyTypeNameFileFacadeDoesNotExposePublicApi() {
        val facade = findClass("com.swetcc.data.core.ResourceKeyTypeNameKt") ?: return
        val publicMembers = facade.declaredMethods.filterPublic() +
            facade.declaredFields.filterPublic() +
            facade.declaredConstructors.filterPublic()

        assertTrue(
            publicMembers.isEmpty(),
            "ResourceKeyTypeNameKt must not expose public JVM API: ${publicMembers.joinToString { it.name }}",
        )
    }

    @Test
    fun defaultResourceManagerResolvePlanImplementationsStayPrivateJvmAbi() {
        val legacyPlanImplementations = listOf(
            "com.swetcc.data.core.DefaultResourceManager\$ResolvePlan\$Await",
            "com.swetcc.data.core.DefaultResourceManager\$ResolvePlan\$Resolve",
        )
        val nestedPlanTypes = DefaultResourceManager::class.java.allNestedTypes()
            .filter { it.name.contains("ResolvePlan") || it.simpleName.endsWith("Resolution") }
            .toList()

        assertTrue(nestedPlanTypes.isNotEmpty(), "DefaultResourceManager resolve plan implementation was not found.")

        (legacyPlanImplementations.mapNotNull(::findClass) + nestedPlanTypes).forEach { type ->
            assertFalse(
                Modifier.isPublic(type.modifiers),
                "${type.name} must not be public JVM ABI.",
            )
        }
    }

    private fun findClass(name: String): Class<*>? =
        try {
            Class.forName(name)
        } catch (_: ClassNotFoundException) {
            null
        }

    private fun <T : Member> Array<T>.filterPublic(): List<T> =
        filter { Modifier.isPublic(it.modifiers) }

    private fun Class<*>.allNestedTypes(): Sequence<Class<*>> =
        declaredClasses.asSequence().flatMap { sequenceOf(it) + it.allNestedTypes() }
}
