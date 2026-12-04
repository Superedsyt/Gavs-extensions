package org.example.myway

import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension

class MyWay : KavExtension {
    override fun start(kav: Kav) {
        val l = L(kav.locale() == "he")
        val rules = Rules(kav.context())
        val hooks = RuleHooks(kav, rules, l)
        val manager = Manager(kav, rules, l)

        // Route rules: hide what breaks a rule, mark what keeps one, and ask Kav's planner for more that do.
        kav.provide("results.filter") { input -> hooks.filter(input) }
        kav.provide("results.annotate") { input -> hooks.annotate(input) }
        kav.provide("results.add") { input -> hooks.add(input) }

        // Where rules are made: a page (pin it as a tab) and the same view under this extension's settings.
        kav.screen("rules") { context, _ -> manager.view(context, true) }
        kav.settingsScreen { context, _ -> manager.view(context, false) }

        kav.log("My Way started with ${rules.all.size} rule(s)")
    }
}
