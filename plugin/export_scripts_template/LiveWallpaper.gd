class_name LiveWallpaper
extends Node

# Invoked when visibility changed. visibe = true.
signal visibility_changed(visibility:bool)

# Invoked when the system window insets change, such as when the status bar,
# navigation bar, or other system UI components become visible or hidden
signal apply_window_insets(L:int,R:int,U:int,D:int)

# Invoked by the system when the device is running low on memory and the
# application should release resources that are not currently needed.
signal trim_memory(level:int)

# Invoked when the wallpaper receives a command, allowing it to perform specific 
# actions based on the command type. This can include responding to user interactions or system events.
signal on_command(action:String, pos:Vector3i, result:bool)

# Invoked when home screen scroll position changes. 
# 'Offset' for fractional position.
# 'PixelOffset' for exact pixel displacement.
signal on_offsets_changed(Offset:Vector2, PixelOffset:Vector2i)

# count_x: horizontal homescreen count, count_y: verical homescreen count
signal homescreen_count_updated(count_x:int,count_y:int)

# Invoked when the user changes a value on the wallpaper's settings screen
# (see define_settings()). Emitted on the main thread.
signal settings_changed(key:String, value:Variant)


# Start the live wallpaper service. return 0 if the device doesn't support live wallpaper service
func start_live_wallpaper_service()->int:
	return get_plugin().startWallpaperService()

# Return true if this process is running as a live wallpaper service.
func is_live_wallpaper()->bool:
	return get_plugin().IsLiveWallpaper()

# Return true if this process is running as a preview live wallpaper. 
func is_preview()-> bool:
	return get_plugin().IsPreview()

# Return true if this app is set as a live wallpaper for lock screen, system or for both.
func is_wallpaper_in_use()->bool:
	return get_plugin().isLiveWallpaperInUse()

# Reset the device wallpaper to the system's defult.
func reset_to_default_Wallpaper()->void:
	get_plugin().ResetToDefaultWallpaper()

# Describe the settings screen that Android shows for this wallpaper (the "Settings"
# button in the wallpaper picker / preview). Call it once at startup, e.g.:
#   define_settings([
#       {"key": "camera", "title": "Camera", "type": "choice",
#        "options": [["top", "Top down"], ["follow", "Follow"]], "default": "top"},
#       {"key": "show_fps", "title": "Show FPS", "type": "bool", "default": false},
#   ])
# "choice" values are Strings, "bool" values are bools. An optional "summary" adds a hint text.
func define_settings(schema:Array)->void:
	_settings_schema = schema
	get_plugin().setSettingsSchema(JSON.stringify(schema))

# All settings, with the defaults from define_settings() for values the user hasn't set.
func get_settings()->Dictionary:
	var values := {}
	for item in _settings_schema:
		values[item.get("key", "")] = item.get("default")
	var stored = JSON.parse_string(get_plugin().getSettingsJson())
	if stored is Dictionary:
		values.merge(stored, true)
	return values

func get_setting(key:String, default:Variant=null)->Variant:
	return get_settings().get(key, default)


enum TrimMemory {
	COMPLETE         = 80, # The system is experiencing a severe memory shortage and might start killing processes.  
	MODERATE         = 60, # Memory is getting tight, and the system suggests freeing up as much memory as possible. 
	BACKGROUND       = 40, # Memory is low, and background processes are strong candidates for termination.
	UI_HIDDEN        = 20, # Memory is low and UI is no longer visible.
	RUNNING_CRITICAL = 15, # System is in a critical memory state and might even terminate foreground processes.
	RUNNING_LOW      = 10, # Memory is running low for foreground processes.
	RUNNING_MODERATE = 5   # Similar to TRIM_MEMORY_MODERATE but applies to foreground processes.
}

func _ready():
	if Engine.has_singleton("LiveWallpaper"):
		_live_wallpaper_plugin = Engine.get_singleton("LiveWallpaper")
		_live_wallpaper_plugin.connect("VisibilityChanged",_visibility_changed)
		_live_wallpaper_plugin.connect("TrimMemory",_trim_memory)
		_live_wallpaper_plugin.connect("ApplyWindowInsets",_apply_window_insets)
		_live_wallpaper_plugin.connect("OnCommand",_on_command)
		_live_wallpaper_plugin.connect("onOffsetsChanged",_on_offsets_changed)
		_live_wallpaper_plugin.connect("onHomeScreenCountUpdated",_on_homeScreen_count_updated)
		_live_wallpaper_plugin.connect("SettingsChanged",_on_settings_changed)

		
		# Optional but importent. pause all process related tasks when wallpaper isn't visible.
		# Note that this won't work with node that has it's Process mode set to 'WhenPaused' or 'Always' 
		visibility_changed.connect(func (visible:bool):
			print("visiblity from gd:%s"%str(visible))
			if visible: 
				get_tree().paused=false
			else:
				get_tree().paused=true
				)
	else:
		printerr("Failed to initialization Android live wallpaper Plugin")

#=============== internals ============ 
var _live_wallpaper_plugin
var _settings_schema:Array = []

func get_plugin():
	if OS.get_name() != "Android":
		printerr("Wrong operating system for LiveWallpaper Plugin")
		return dummy;
	return _live_wallpaper_plugin

func _visibility_changed(visibility:bool)->void:
	visibility_changed.emit(visibility)

func _trim_memory(level:TrimMemory)->void:
	trim_memory.emit(level)

func _apply_window_insets(L:int,R:int,U:int,D:int)->void:
	apply_window_insets.emit(L,R,U,D)

func _on_command(action:String,x:int,y:int,z:int,result:bool):
	on_command.emit(action,Vector3i(x,y,z),result)

func _on_offsets_changed(xOffset,yOffset,xPixelOffset,yPixelOffset):
	on_offsets_changed.emit(Vector2(xOffset,yOffset),Vector2i(xPixelOffset,yPixelOffset))

func _on_homeScreen_count_updated(count_x:int,count_y:int):
	homescreen_count_updated.emit(count_x,count_y)

# Comes from Android's UI thread: hand it over to Godot's main thread.
func _on_settings_changed(key:String):
	_emit_setting.call_deferred(key)

func _emit_setting(key:String):
	settings_changed.emit(key, get_setting(key))

class dummy:
	static func startWallpaperService()->int:return 0 
	static func IsPreview()-> bool:return false
	static func isLiveWallpaperInUse()->bool:return false
	static func ResetToDefaultWallpaper()->void:pass
	static func IsLiveWallpaper()->bool:return false
	static func setSettingsSchema(_json:String)->void:pass
	static func getSettingsJson()->String:return "{}"
