# FinTrack Android

## API address

The debug build defaults to `http://127.0.0.1:8080/` and expects ADB reverse
forwarding from the emulator to the host. Start the API, then run:

```sh
adb reverse tcp:8080 tcp:8080
```

Override the debug API address with the Gradle property or environment variable
if you prefer the standard emulator host alias (`10.0.2.2`) or another setup:

```sh
./gradlew assembleDebug -PfintrackDebugApiUrl=http://10.0.2.2:8080/
```

`FINTRACK_DEBUG_API_URL` can be used instead of the Gradle property. For a
physical device, use the host machine's LAN address (for example,
`http://192.168.1.20:8080/`) and ensure Docker publishes port 8080 and the
device can reach that address.

Release builds require HTTPS. Set `fintrackApiUrl` or `FINTRACK_API_URL` to
the production API address when building:

```sh
./gradlew assembleRelease -PfintrackApiUrl=https://api.example.com/
```

The release build intentionally does not allow cleartext HTTP.
