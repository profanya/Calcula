package com.example.expressivecalculator

import android.content.Intent
import android.util.Log
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.CarText
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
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
        return try {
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
                    val title = item.expression.take(120)
                    val text = ("= ${item.result}").take(120)
                    listBuilder.addItem(
                        Row.Builder()
                            .setTitle(title)
                            .addText(text)
                            .build()
                    )
                }
            }
            val header = Header.Builder()
                .setTitle(CarText.create("История вычислений"))
                .build()
            ListTemplate.Builder()
                .setHeader(header)
                .setSingleList(listBuilder.build())
                .build()
        } catch (t: Throwable) {
            Log.e("CalculaAA", "onGetTemplate failed", t)
            val errRow = Row.Builder()
                .setTitle("Ошибка")
                .addText((t.message ?: t.javaClass.simpleName).take(120))
                .build()
            PaneTemplate.Builder(Pane.Builder().addRow(errRow).build())
                .setTitle("Калькуля")
                .build()
        }
    }
}