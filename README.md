# ANON — Android device anonymisation

ANON is an Android privacy and device-anonymisation application. It combines identity-surface controls, network filtering and location controls to reduce the amount of device and connection information exposed during app activity.

## Privacy layers

ANON brings together several privacy controls:

- **Device fingerprint controls** — choose and save a browser user-agent preset or custom user-agent string for the device fingerprint layer.
- **Proxy path** — a saved proxy layer setting presented in the app, with its own Shield-opened status screen.
- **GPS location** — preview a saved location or the device's actual location on an OpenStreetMap-based map, with address lookup for saved locations.
- **DNS firewall** — filters DNS lookups using the EasyList and EasyPrivacy domain lists.
- **Agent loop** — the background protection agent that coordinates feature state on the device.

Coverage depends on Android version, device implementation, application behaviour, routing configuration and the permissions available to the installed build. Spoofing and filtering do not guarantee complete anonymity or prevent every form of identification.



