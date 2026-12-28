-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.example.expressivecalculator.NativeBridge { *; }

-keep class com.example.expressivecalculator.CalculatorCarAppService { *; }
-keep class com.example.expressivecalculator.CalculatorCarSession { *; }
-keep class com.example.expressivecalculator.CalculatorCarScreen { *; }
-keep class com.example.expressivecalculator.InstallResultReceiver { *; }