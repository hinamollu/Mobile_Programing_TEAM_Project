> This document keeps the plan as proposed. What was actually built and what changed is listed in [As built](#as-built) at the end.

- Purpose and Necessity

    **Problem to solve:** When arranging furniture in a room, taking into account the door's swing radius and the window positions often ends up forcing you to overhaul the entire layout. This app makes furniture arrangement easy in such cases.

    **Target users:** Customers who want to rearrange their room furniture on a large scale. It is also effective when moving furniture between different rooms or completely changing the furniture layout within a single room.

- Main Features

    **Core Feature 1:** Manage rooms and furniture separately across multiple room-layout projects

    **Core Feature 2:** Place furniture within grid cells when arranging a room, taking window and door positions into account

- App Flowchart

    The main screen consists of 4 tabs

    1. My Room List
        - My Room List flowchart

            **Main Screen**

            ============================================

            When the (+) button is pressed: An "Add Room" popup appears with "Use Preset" and "Create Custom Room" buttons.

            The following screen appears.

            Room name
            Width and length
            Number of doors and door width
            Number of windows and window height
            Number of outlets

            ===============================================

            When the … button next to each room in the list is pressed:

            Edit Room > Leads to the settings screen above

            Delete Room > Shows a confirmation popup when clicked; deleted when confirmed once more

    2. My Furniture List
        - My Furniture List flowchart

            When the (+) button is pressed:

            A screen similar to My Rooms above appears.

            Furniture name/Furniture type
            Width, length, height

            ==============================

            When the … button is pressed:

            Edit Furniture
            Delete Furniture
            Duplicate Furniture

    3. My Room Decorating Projects
        - My Room Projects flowchart

            Each room project is displayed as a list.

            ================================

            (+) New Project button:

            Project name
            Base room
            ======================

            … button:

            Edit Project
            Delete Project
            Duplicate Project

    4. Differentiating Features

        **Placement warnings for doors, windows and outlets:** While furniture is dragged or rotated, the placement
        screen warns about furniture that blocks a door's 90° swing, stands taller than a window sill and covers the
        window, or may cover an outlet. Overlapping furniture and furniture outside the room are reported too.
        (`PlacementCollision.check`, warning area of the placement screen)

        **Co-editing with friends:** Invite a friend to a project and edit the same layout together. When one person
        moves furniture, the other screen shows it within 5 seconds. (Project menu "멤버 초대", placement screen)

        **Comparing layouts:** Create and duplicate several layouts in one project to compare arrangements of the same room.

- UI Overview

    ![Preview](/docs/assets/preview.png)

    #### Bottom Bar

    Rooms/Furniture/Layout/Settings

    #### My Rooms

    A screen showing the list of rooms
    Displays each room's name and size

    Implemented so that the … button next to each room opens a popup with Delete Room/Edit Room buttons

    Implemented so that a new room can be added with the + button at the bottom

    #### My Furniture

    Similar to the Rooms screen, but implemented so that height can also be set (the image above only shows width and length, but height is actually displayed as well)

    Furniture width, length, and height can be set.

    #### Create Room

    Room name, width and length, number of doors, and number of windows can be set

    (Not shown in the image, but designed this way to account for rooms with an attached bathroom or rooms with multiple windows. Also, rather than setting door positions in advance as shown in the image, door and window positions are set directly on the room layout screen)

    #### Arrange

    Furniture is placed within grid cells, as shown on the screen

    The … button at the top opens a popup where furniture and other items can be added

    For doors, the width can be set, and the collision range is determined based on the width and the opening direction.
    Doors remain fixed to the room's walls and are positioned by moving them horizontally/vertically like furniture

    For windows, three values can be set: width, height, and height above the floor.
    The warning range is set based on the height above the floor and the width

    As shown in the image, overlapping furniture is marked with yellow grid cells


Technologies Used

> The stack below is the original plan. The app uses its own server instead of Firebase and Room DB; see [As built](#as-built).

#### 1. Android Jetpack Components

  RecyclerView : A list widget that makes scrolling smooth when displaying dozens of rooms or furniture items, by recycling cells (Views) that have scrolled off-screen—applying only new data to them instead of removing them from memory

  ConstraintLayout : A view group that positions elements such as furniture images and buttons by connecting them like rubber bands to each other's edges or to the screen edges, keeping UI proportions intact even across different smartphone screen sizes

#### 2. Data Storage

  SharedPreferences : A built-in Android feature that stores very simple, lightweight data such as text or numbers as "key-value" pairs, like a notepad. Used to store simple settings that don't need to be structured as complex tables, such as "the name of the last room being edited" or "whether the app is being launched for the first time (to show the guide popup)"

  Room (SQLite-based) : Uses SQLite, an on-device database, to permanently store complex core data organized in columns like an Excel spreadsheet—such as multiple room lists, room width and length, and the names and on-screen positions (X, Y coordinates) of dozens of furniture items

#### 3. Network

  Using the Firebase SDK : Network processing is handled using the Firebase SDK, Firebase's dedicated communication library

#### 4. Using Firebase

Authentication : Handles user login and issues unique identifiers (UIDs)

Firestore : Real-time synchronization of furniture layout data, and permission management via security rules so that only invited roommates (UIDs) can access it

Role Assignment

Lead Frontend : Yunseok Oh

Lead Backend : Minhyung Lee

Project Lead & Developer : Junha Kang

## As built

The final app implements every core feature of the proposal: room and furniture management, projects with layouts,
and grid placement with door and window warnings. Differences from the proposal and their reasons:

| Item | Proposal | As built | Reason |
| --- | --- | --- | --- |
| Data storage | On-device Room DB, Firebase Firestore | Own server (`server/`, Bun, Hono, Drizzle, SQLite) called through Retrofit | Keep linked data (projects, layouts, member roles) and owner/editor permission checks in one place |
| Login | Firebase Authentication | Email sign-up and login on the server; the token is kept in SharedPreferences | Authentication moved to the same server as the data |
| Co-editing sync | Firestore real-time sync | Check the project revision every 5 seconds and reload only when it changed | The server bumps a revision on every change, so no extra infrastructure is needed |
| Sharing | Only invited roommates (UIDs) can access | Friend request by email → accept → the project owner invites a friend → the invitee accepts | Strangers cannot join a project without an accepted friendship |
| Bottom bar | Room / Furniture / Layout / Settings | Room / Furniture / Layout / My Page | Account info, logout and friends live in one tab instead of Settings |
| Creating a room | Counts of doors, windows and outlets | Positioned elements instead of counts: the "문·창문·콘센트" card in the room editor and "방 환경 설정" on the placement screen | Counts alone cannot tell where a door swings or where a window is |
| Room presets | "Use preset" popup behind (+) | Size preset chips on the add room form (원룸, 작은방, 안방, 거실) | No extra popup before typing |
| Adding furniture to a layout | ⋯ menu on the placement screen | Pick furniture on the project's layout screen, then "배치하기"; the placement ⋯ menu adds doors, windows and outlets | The placement screen focuses on positions; choosing furniture happens in the list |
| SharedPreferences | Last edited room, first launch flag | Login token and whether the first-run hint was shown | Data lives on the server, so the device keeps only the session and the hint flag |
