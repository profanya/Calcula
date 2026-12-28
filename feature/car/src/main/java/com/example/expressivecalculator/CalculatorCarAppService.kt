package com.example.expressivecalculator

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.CarText
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator

class CalculatorCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession(): Session = CalculatorCarSession()
}

private class CalculatorCarSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen = CalculatorCarScreen(carContext)
}

private class CalculatorCarScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val history = CalcPrefs.loadHistory(carContext)
        val listBuilder = ItemList.Builder()
        if (history.isEmpty()) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("История пуста")
                    .addText("Выполните расчёт на телефоне")
                    .build()
            )
        } else {
            history.take(15).forEach { item ->
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(item.expression)
                        .addText("= ${item.result}")
                        .build()
                )
            }
        }
        val header = Header.Builder()
            .setTitle(CarText.create("История вычислений"))
            .setStartHeaderAction(Action.APP_ICON)
            .build()
        return ListTemplate.Builder()
            .setHeader(header)
            .setSingleList(listBuilder.build())
            .build()
    }
}