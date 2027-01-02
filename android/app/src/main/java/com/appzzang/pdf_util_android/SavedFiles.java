package com.appzzang.pdf_util_android;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import java.util.*;
import org.json.*;

/** Documents this app has saved, newest first. Only the location is kept, never a copy. */
final class SavedFiles {
    private static final int LIMIT=30;
    static final class Item {
        final Uri uri; final String name; final long time;
        Item(Uri uri,String name,long time){this.uri=uri;this.name=name;this.time=time;}
    }
    private final Context context;
    private final SharedPreferences store;

    SavedFiles(Context context){
        this.context=context;
        store=context.getSharedPreferences("saved",Context.MODE_PRIVATE);
    }
    List<Item> list(){
        List<Item> items=new ArrayList<>();
        try{
            JSONArray array=new JSONArray(store.getString("files","[]"));
            for(int i=0;i<array.length();i++){
                JSONObject o=array.getJSONObject(i);
                items.add(new Item(Uri.parse(o.getString("uri")),o.getString("name"),o.getLong("time")));
            }
        }catch(JSONException ignored){}
        return items;
    }
    void add(Uri uri,String name){
        try{context.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException ignored){} // Some providers grant access for this run only.
        List<Item> items=list();
        items.removeIf(item->item.uri.equals(uri));
        items.add(0,new Item(uri,name,System.currentTimeMillis()));
        while(items.size()>LIMIT)release(items.remove(items.size()-1).uri);
        write(items);
    }
    /** Forgets the entry. The document itself stays where it is. */
    void remove(Uri uri){
        List<Item> items=list();
        items.removeIf(item->item.uri.equals(uri));
        release(uri);
        write(items);
    }
    private void release(Uri uri){
        try{context.getContentResolver().releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException ignored){}
    }
    private void write(List<Item> items){
        JSONArray array=new JSONArray();
        try{
            for(Item item:items)array.put(new JSONObject().put("uri",item.uri.toString())
                .put("name",item.name).put("time",item.time));
        }catch(JSONException e){throw new IllegalStateException(e);}
        store.edit().putString("files",array.toString()).apply();
    }
}
