package dev.jason.gboardpatches.patches.gboard.features.keypresshaptics

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import dev.jason.gboardpatches.patches.gboard.shared.addHelperMethodIfMissing
import dev.jason.gboardpatches.patches.gboard.shared.findMutableMethodOrThrow
import dev.jason.gboardpatches.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import dev.jason.gboardpatches.patches.gboard.shared.isFieldReference
import dev.jason.gboardpatches.patches.gboard.shared.mutableClass
import dev.jason.gboardpatches.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import dev.jason.gboardpatches.patches.gboard.shared.runtimeabi.RuntimeCallId
import dev.jason.gboardpatches.patches.shared.Constants.COMPATIBILITY_GBOARD

internal val gboardBackspaceHapticsBytecodePatch = bytecodePatch(
    description = "Play Gboard's own key vibration for each repeated delete while Backspace is held.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        val owner = mutableClass(POINTER_CLASS)
        listOf(REPEAT_COUNT_FIELD to "I", KEY_VIEW_FIELD to KEY_VIEW_TYPE).forEach { (name, type) ->
            check(owner.fields.any { it.name == name && it.type == type }) {
                "Missing $name:$type in $POINTER_CLASS"
            }
        }
        check(mutableClass(KEY_DATA_CLASS).fields.any { it.name == KEY_CODE_FIELD && it.type == "I" }) {
            "Missing key code in $KEY_DATA_CLASS"
        }
        findMutableMethodOrThrow(ACTION_CLASS, ACTION_KEY_METHOD, KEY_DATA_CLASS, emptyList())
        findMutableMethodOrThrow(PRESS_EFFECT_HOLDER, "a", PRESS_EFFECT_CLASS, emptyList())
        check(mutableClass(PRESS_EFFECT_CLASS).methods.any {
            it.name == "d" && it.returnType == "V" &&
                it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/view/View;", "I")
        }) { "Missing key vibration in $PRESS_EFFECT_CLASS" }
        val send = findMutableMethodOrThrow(POINTER_CLASS, SEND_ACTION_NAME, "V", SEND_ACTION_PARAMETERS)
        check(!AccessFlags.STATIC.isSet(send.accessFlags)) { "Expected an instance key action" }
        // This method alone counts a held key's repeats, and increments the count after sending.
        check(send.implementation!!.instructions.any {
            it.opcode == Opcode.IPUT && it.isFieldReference("$POINTER_CLASS->$REPEAT_COUNT_FIELD:I")
        }) { "Repeat count drift in $POINTER_CLASS->$SEND_ACTION_NAME" }
        owner.addBackspaceHapticHelper()
        send.addInstructions(
            0, "invoke-static/range {p0 .. p1}, $POINTER_CLASS->$HELPER_NAME($POINTER_CLASS$ACTION_CLASS)V",
        )
    }
}

private fun MutableClass.addBackspaceHapticHelper() {
    check(methods.none { it.name == HELPER_NAME }) { "Backspace haptic helper collision" }
    addHelperMethodIfMissing(
        HELPER_NAME, listOf(POINTER_CLASS, ACTION_CLASS), "V",
        AccessFlags.PUBLIC.value or AccessFlags.STATIC.value or AccessFlags.FINAL.value,
        HELPER_REGISTERS,
        "return-void",
    )
    methods.single { it.name == HELPER_NAME }.addInstructionsWithLabels(
        0,
        """
            iget v1, p0, $POINTER_CLASS->$REPEAT_COUNT_FIELD:I
            if-lez v1, :done
            invoke-virtual {p1}, $ACTION_CLASS->$ACTION_KEY_METHOD()$KEY_DATA_CLASS
            move-result-object v0
            if-eqz v0, :done
            iget v0, v0, $KEY_DATA_CLASS->$KEY_CODE_FIELD:I
            ${RuntimeCallEmitter.invoke(RuntimeCallId.BACKSPACE_HAPTICS_RUNTIME_SHOULD_VIBRATE, "v0, v1")}
            move-result v0
            if-eqz v0, :done
            invoke-static {}, $PRESS_EFFECT_HOLDER->a()$PRESS_EFFECT_CLASS
            move-result-object v0
            iget-object v1, p0, $POINTER_CLASS->$KEY_VIEW_FIELD:$KEY_VIEW_TYPE
            const/4 v2, 0x0
            invoke-interface {v0, v1, v2}, $PRESS_EFFECT_CLASS->d(Landroid/view/View;I)V
            :done
            nop
        """.trimIndent(),
    )
}

/** One touch on the keyboard, and the key it holds. */
private const val POINTER_CLASS = "Lqmf;"
private const val REPEAT_COUNT_FIELD = "L"
private const val KEY_VIEW_FIELD = "n"
private const val KEY_VIEW_TYPE = "Lcom/google/android/libraries/inputmethod/widgets/SoftKeyView;"
private const val SEND_ACTION_NAME = "s"
private const val ACTION_CLASS = "Lcom/google/android/libraries/inputmethod/metadata/ActionDef;"
private const val ACTION_KEY_METHOD = "b"
private val SEND_ACTION_PARAMETERS = listOf(
    ACTION_CLASS, "Lcom/google/android/libraries/inputmethod/metadata/SoftKeyDef;",
    "J", "Z", "J", "I",
)
private const val KEY_DATA_CLASS = "Lqey;"
private const val KEY_CODE_FIELD = "c"
private const val PRESS_EFFECT_HOLDER = "Lpxk;"
private const val PRESS_EFFECT_CLASS = "Lpxm;"
private const val HELPER_NAME = "jasondevBackspaceRepeatHaptic"
// Three locals and two parameters.
private const val HELPER_REGISTERS = 5
