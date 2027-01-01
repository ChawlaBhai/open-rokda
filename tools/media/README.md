# The pictures in docs/media

Everything there is the app itself on an Android emulator, with the sample data and invented people. To make them again you need Python 3, ffmpeg, libwebp, Chrome and an emulator of 1080 x 2340. Work from the root of the repository.

```bash
./gradlew :app:installDebug
export SERIAL=emulator-5554 OUT=shots
python3 tools/media/phone.py clean tap "Try sample data" tap Type wait 1 tap "<edit>" rec type 24 slow "chai 40, auto 120 yesterday, rent 15k" tap "Add 3" stop
python3 tools/media/scenes.py shots        # all pictures, or name one: hero
```

`phone.py` taps, types and films; its first lines list the steps. `scenes.py` names the recordings it expects, and puts them into plain frames. The vault never shows up: Android keeps it out of screenshots.
