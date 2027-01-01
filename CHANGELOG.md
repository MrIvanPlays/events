# Changelog

## [1.0.2](https://github.com/MrIvanPlays/events/compare/v1.0.2-SNAPSHOT...v1.0.2) (2027-01-01)


### Features

* add continuation timeouts and pass the event and listener to ExceptionLogger ([6f6107c](https://github.com/MrIvanPlays/events/commit/6f6107c004819d3274db31ac4d805012850707bd))
* add GenericResult#toString (2324036) ([720c484](https://github.com/MrIvanPlays/events/commit/720c484019bd1d0b1ea58e61b5e84bcd587ca660))
* add module-info.java, the module is named com.mrivanplays.events (2324036) ([720c484](https://github.com/MrIvanPlays/events/commit/720c484019bd1d0b1ea58e61b5e84bcd587ca660))


### Bug Fixes

* continue event fires on the bus executor after an asynchronous resume (2324036) ([720c484](https://github.com/MrIvanPlays/events/commit/720c484019bd1d0b1ea58e61b5e84bcd587ca660))


### Performance Improvements

* cache the sorted listeners instead of copying them on every fire (2324036) ([720c484](https://github.com/MrIvanPlays/events/commit/720c484019bd1d0b1ea58e61b5e84bcd587ca660))
