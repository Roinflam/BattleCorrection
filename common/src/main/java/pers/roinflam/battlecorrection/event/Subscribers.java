package pers.roinflam.battlecorrection.event;

/**
 * 本模组总线的订阅类登记表，平台入口照它调 {@code BattleBus.registerAll}。
 * 写类名字符串，专用服上不去加载客户端订阅类。新加订阅类要在这里登记，构建时 checkSourceRules 会核对。
 * 同档里没写 order 的监听按这里的先后执行。
 */
public final class Subscribers {

    public static final String[] COMMON = {
            "pers.roinflam.battlecorrection.attributes.AttributeAlmightyBloodthirsty",
            "pers.roinflam.battlecorrection.attributes.AttributeArrowDamage",
            "pers.roinflam.battlecorrection.attributes.AttributeBloodthirsty",
            "pers.roinflam.battlecorrection.attributes.AttributeBowSpeed",
            "pers.roinflam.battlecorrection.attributes.AttributeCriticalHitDamage",
            "pers.roinflam.battlecorrection.attributes.AttributeCustomCriticalChance",
            "pers.roinflam.battlecorrection.attributes.AttributeCustomCriticalDamage",
            "pers.roinflam.battlecorrection.attributes.AttributeIgnoreDamage",
            "pers.roinflam.battlecorrection.attributes.AttributeImmuneDamage",
            "pers.roinflam.battlecorrection.attributes.AttributeJumpLift",
            "pers.roinflam.battlecorrection.attributes.AttributeMagicDamage",
            "pers.roinflam.battlecorrection.attributes.AttributePreparationSpeed",
            "pers.roinflam.battlecorrection.attributes.AttributeProjectileDamage",
            "pers.roinflam.battlecorrection.attributes.AttributeReducedFallDamage",
            "pers.roinflam.battlecorrection.attributes.AttributeRestoreHeal",
            "pers.roinflam.battlecorrection.event.AttributesEventListener",
            "pers.roinflam.battlecorrection.event.DamageEventListener",
            "pers.roinflam.battlecorrection.event.FoodEventListener",
            "pers.roinflam.battlecorrection.event.InjuryEventListener",
            "pers.roinflam.battlecorrection.item.manage.EnemyStaff$SelectionCleaner",
            "pers.roinflam.battlecorrection.utils.util.EntityLivingUtil",
    };

    public static final String[] CLIENT = {
            "pers.roinflam.battlecorrection.client.editor.ItemEditorClient$ForgeBusEvents",
            "pers.roinflam.battlecorrection.handlers.TooltipHandler",
    };

    private Subscribers() {
    }
}
