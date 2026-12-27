package com.parkmate.companion

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import java.time.LocalDate

private data class ParkMateExpense(val id:String,val category:String,val amount:Double,val date:String,val odometer:Long,val vendor:String,val note:String)

@Composable
internal fun NativeExpenseTrackerScreen(db:FirebaseFirestore,uid:String,ink:Color,panel:Color,accent:Color,muted:Color) {
    val categories=listOf("Fuel","Service","Repairs","Insurance","Parking","Cleaning","Accessories","Other")
    var vehicles by remember { mutableStateOf<List<Pair<String,String>>>(emptyList()) }
    var vehicleId by remember { mutableStateOf("") }
    var vehicleName by remember { mutableStateOf("") }
    var vehicleMenu by remember { mutableStateOf(false) }
    var expenses by remember { mutableStateOf<List<ParkMateExpense>>(emptyList()) }
    var category by remember { mutableStateOf("Fuel") }
    var categoryMenu by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var odometer by remember { mutableStateOf("") }
    var vendor by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var entitled by remember { mutableStateOf(false) }
    var accessReady by remember { mutableStateOf(false) }

    DisposableEffect(uid) {
        val listeners=mutableListOf<ListenerRegistration>()
        var sub:com.google.firebase.firestore.DocumentSnapshot?=null
        var flags:Map<String,Any> = emptyMap()
        var overrides:Map<String,Any> = emptyMap()
        var a=false; var b=false; var c=false
        fun refresh(){ if(a&&b&&c){ entitled=nativeHasPremiumFeature("vehicleCare",sub,flags,overrides); accessReady=true } }
        listeners+=db.collection("subscriptions").document(uid).addSnapshotListener { s,_->sub=s;a=true;refresh() }
        listeners+=db.collection("appConfig").document("featureFlags").addSnapshotListener { s,_->
            @Suppress("UNCHECKED_CAST") flags=s?.get("flags") as? Map<String,Any> ?: emptyMap()
            b=true;refresh()
        }
        listeners+=db.collection("userFeatureAccess").document(uid).addSnapshotListener { s,_->
            @Suppress("UNCHECKED_CAST") overrides=s?.get("overrides") as? Map<String,Any> ?: emptyMap()
            c=true;refresh()
        }
        listeners+=db.collection("users").document(uid).collection("vehicles").addSnapshotListener { s,e->
            if(e!=null){status=e.localizedMessage ?: "Could not load vehicles.";return@addSnapshotListener}
            val list=s?.documents.orEmpty().mapNotNull { d->d.getString("registration")?.let { d.id to it } }
            vehicles=list
            if(list.none{it.first==vehicleId}){vehicleId=list.firstOrNull()?.first.orEmpty();vehicleName=list.firstOrNull()?.second.orEmpty()}
        }
        onDispose{listeners.forEach{it.remove()}}
    }
    DisposableEffect(uid,vehicleId,entitled) {
        if(vehicleId.isBlank()||!entitled){expenses=emptyList();onDispose{}}
        else{
            val l=db.collection("users").document(uid).collection("vehicles").document(vehicleId).collection("vehicleExpenses")
                .orderBy("date",Query.Direction.DESCENDING).limit(250).addSnapshotListener{s,e->
                    if(e!=null){status=e.localizedMessage ?: "Could not load expenses.";return@addSnapshotListener}
                    expenses=s?.documents.orEmpty().map{d->ParkMateExpense(d.id,d.getString("category")?:"Other",d.getDouble("amount")?:0.0,d.getString("date")?:"",d.getLong("odometer")?:0L,d.getString("vendor")?:"",d.getString("note")?:"")}
                }
            onDispose{l.remove()}
        }
    }
    val month=LocalDate.now().toString().take(7)
    val monthly=expenses.filter{it.date.startsWith(month)}.sumOf{it.amount}
    val total=expenses.sumOf{it.amount}
    val breakdown=expenses.filter{it.date.startsWith(month)}.groupBy{it.category}.mapValues{it.value.sumOf{e->e.amount}}
    fun reset(){category="Fuel";amount="";date=LocalDate.now().toString();odometer="";vendor="";note="";editId=null}
    fun save(){
        val value=amount.toDoubleOrNull()
        if(value==null||value<=0){status="Enter a valid amount.";return}
        if(runCatching{LocalDate.parse(date)}.isFailure){status="Date must use YYYY-MM-DD.";return}
        val km=odometer.toLongOrNull()?:0L
        if(km<0){status="Odometer cannot be negative.";return}
        busy=true;status=""
        val data=hashMapOf<String,Any>("category" to category,"amount" to value,"date" to date,"odometer" to km,"vendor" to vendor.trim(),"note" to note.trim(),"updatedAt" to System.currentTimeMillis())
        val col=db.collection("users").document(uid).collection("vehicles").document(vehicleId).collection("vehicleExpenses")
        if(editId==null){
            data["createdAt"]=System.currentTimeMillis()
            col.add(data).addOnSuccessListener{busy=false;status="Expense saved.";reset()}.addOnFailureListener{busy=false;status=it.localizedMessage?:"Could not save expense."}
        }else{
            col.document(editId!!).update(data).addOnSuccessListener{busy=false;status="Expense updated.";reset()}.addOnFailureListener{busy=false;status=it.localizedMessage?:"Could not update expense."}
        }
    }

    Column(Modifier.fillMaxSize().background(ink).verticalScroll(rememberScrollState()).imePadding().padding(16.dp).padding(bottom=52.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
        Text("VEHICLE FINANCE",color=accent,fontSize=10.sp,letterSpacing=1.6.sp,fontWeight=FontWeight.Bold)
        Text("Expense Tracker",color=Color.White,fontSize=27.sp,fontWeight=FontWeight.ExtraBold)
        Text("Track fuel, service, repairs, insurance and everyday running costs.",color=muted,fontSize=12.sp)
        if(!accessReady) LinearProgressIndicator(Modifier.fillMaxWidth(),color=accent)
        else if(!entitled) Card(colors=CardDefaults.cardColors(containerColor=panel)){Column(Modifier.padding(16.dp)){Text("Pro feature · Vehicle Care",color=Color.White,fontWeight=FontWeight.Bold);Text("Expense Tracker is included with an active Pro plan.",color=muted,fontSize=12.sp)}}
        else if(vehicles.isEmpty()) Text("Add a vehicle in My Garage first.",color=muted)
        else{
            Box{
                OutlinedTextField(value=vehicleName,onValueChange={},readOnly=true,label={Text("Vehicle")},modifier=Modifier.fillMaxWidth().clickable{vehicleMenu=true})
                DropdownMenu(vehicleMenu,{vehicleMenu=false}){vehicles.forEach{v->DropdownMenuItem(text={Text(v.second)},onClick={vehicleId=v.first;vehicleName=v.second;vehicleMenu=false;reset()})}}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Card(Modifier.weight(1f),colors=CardDefaults.cardColors(containerColor=panel)){Column(Modifier.padding(13.dp)){Text("THIS MONTH",color=muted,fontSize=9.sp);Text("₹"+ "%.0f".format(monthly),color=accent,fontSize=22.sp,fontWeight=FontWeight.Bold)}}
                Card(Modifier.weight(1f),colors=CardDefaults.cardColors(containerColor=panel)){Column(Modifier.padding(13.dp)){Text("RECORDED TOTAL",color=muted,fontSize=9.sp);Text("₹"+ "%.0f".format(total),color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold)}}
            }
            Card(colors=CardDefaults.cardColors(containerColor=panel)){
                Column(Modifier.fillMaxWidth().padding(13.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(if(editId==null)"Add expense" else "Edit expense",color=Color.White,fontWeight=FontWeight.Bold)
                    Box{
                        OutlinedTextField(value=category,onValueChange={},readOnly=true,label={Text("Category")},modifier=Modifier.fillMaxWidth().clickable{categoryMenu=true})
                        DropdownMenu(categoryMenu,{categoryMenu=false}){categories.forEach{v->DropdownMenuItem(text={Text(v)},onClick={category=v;categoryMenu=false})}}
                    }
                    OutlinedTextField(amount,{amount=it.filter{ch->ch.isDigit()||ch=='.'}.take(10)},label={Text("Amount (₹) *")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(date,{date=it.take(10)},label={Text("Date (YYYY-MM-DD)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(odometer,{odometer=it.filter(Char::isDigit).take(9)},label={Text("Odometer (km)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(vendor,{vendor=it.take(80)},label={Text("Station / workshop")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(note,{note=it.take(300)},label={Text("Notes")},minLines=2,modifier=Modifier.fillMaxWidth())
                    Button(onClick={save()},enabled=!busy&&vehicleId.isNotBlank(),modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=accent,contentColor=ink)){Text(if(busy)"Saving…" else if(editId==null)"Save expense" else "Update expense")}
                    if(editId!=null) TextButton(onClick={reset()}){Text("Cancel edit",color=muted)}
                }
            }
            if(breakdown.isNotEmpty()) Card(colors=CardDefaults.cardColors(containerColor=panel)){Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){Text("MONTHLY BREAKDOWN",color=accent,fontSize=10.sp,fontWeight=FontWeight.Bold);breakdown.toList().sortedByDescending{it.second}.forEach{row->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(row.first,color=Color.White,fontSize=12.sp);Text("₹"+ "%.0f".format(row.second),color=muted,fontSize=12.sp)}}}}
            Text("RECENT EXPENSES",color=accent,fontSize=10.sp,fontWeight=FontWeight.Bold)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max=320.dp),verticalArrangement=Arrangement.spacedBy(7.dp),contentPadding=PaddingValues(bottom=36.dp)){
                items(expenses,key={it.id}){item->
                    Card(colors=CardDefaults.cardColors(containerColor=panel)){
                        Row(Modifier.fillMaxWidth().padding(11.dp),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                                Text(item.category+(if(item.vendor.isNotBlank())" · "+item.vendor else ""),color=Color.White,fontWeight=FontWeight.SemiBold)
                                Text(item.date+(if(item.odometer>0)" · "+item.odometer+" km" else ""),color=muted,fontSize=11.sp)
                                if(item.note.isNotBlank())Text(item.note,color=muted,fontSize=11.sp)
                            }
                            Text("₹"+ "%.0f".format(item.amount),color=accent,fontWeight=FontWeight.Bold)
                            IconButton(onClick={editId=item.id;category=item.category;amount=item.amount.toString();date=item.date;odometer=if(item.odometer>0)item.odometer.toString()else"";vendor=item.vendor;note=item.note}){Icon(Icons.Default.Edit,null,tint=accent)}
                            IconButton(onClick={busy=true;db.collection("users").document(uid).collection("vehicles").document(vehicleId).collection("vehicleExpenses").document(item.id).delete().addOnSuccessListener{busy=false;status="Expense deleted."}.addOnFailureListener{busy=false;status=it.localizedMessage?:"Could not delete expense."}},enabled=!busy){Icon(Icons.Default.Delete,null,tint=Color(0xFFFF9999))}
                        }
                    }
                }
            }
        }
        if(status.isNotBlank())Text(status,color=accent,fontSize=11.sp)
    }
}
